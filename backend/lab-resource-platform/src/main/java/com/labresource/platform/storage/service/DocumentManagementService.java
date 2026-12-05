package com.labresource.platform.storage.service;

import com.labresource.platform.calibration.entity.CalibrationRecord;
import com.labresource.platform.calibration.repository.CalibrationRecordRepository;
import com.labresource.platform.common.security.ResourceAccessPolicy;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.repository.WorkOrderRepository;
import com.labresource.platform.storage.dto.StoredDocumentDto;
import com.labresource.platform.storage.entity.StoredDocument;
import com.labresource.platform.storage.repository.StoredDocumentRepository;
import com.labresource.platform.user.repository.UserRepository;
import org.springframework.core.io.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

@Service
public class DocumentManagementService {

    public static final String TYPE_CALIBRATION_CERT = "CALIBRATION_CERTIFICATE";
    public static final String TYPE_EQUIPMENT_MANUAL = "EQUIPMENT_MANUAL";
    public static final String TYPE_MAINTENANCE_REPORT = "MAINTENANCE_REPORT";

    private final StoredDocumentRepository documentRepository;
    private final FileStorageService fileStorageService;
    private final CalibrationRecordRepository calibrationRepository;
    private final EquipmentRepository equipmentRepository;
    private final WorkOrderRepository workOrderRepository;
    private final UserRepository userRepository;
    private final ResourceAccessPolicy resourceAccess;

    public DocumentManagementService(
            StoredDocumentRepository documentRepository,
            FileStorageService fileStorageService,
            CalibrationRecordRepository calibrationRepository,
            EquipmentRepository equipmentRepository,
            WorkOrderRepository workOrderRepository,
            UserRepository userRepository,
            ResourceAccessPolicy resourceAccess) {
        this.documentRepository = documentRepository;
        this.fileStorageService = fileStorageService;
        this.calibrationRepository = calibrationRepository;
        this.equipmentRepository = equipmentRepository;
        this.workOrderRepository = workOrderRepository;
        this.userRepository = userRepository;
        this.resourceAccess = resourceAccess;
    }

    @Transactional
    public StoredDocumentDto uploadCalibrationCertificate(Long calibrationId, MultipartFile file, Authentication auth) {
        CalibrationRecord cal = calibrationRepository.findById(calibrationId)
                .orElseThrow(() -> new IllegalArgumentException("Calibration record not found: " + calibrationId));
        Equipment eq = cal.getEquipment();
        assertEquipmentWriteAccess(eq, auth);

        // Replace existing certificate safely: upload new -> save DB -> delete old
        List<StoredDocument> existing = documentRepository.findByEntityTypeAndEntityIdOrderByUploadedAtDesc(TYPE_CALIBRATION_CERT, calibrationId);
        StoredDocumentDto saved = storeAndSave(eq.getInstitutionId(), TYPE_CALIBRATION_CERT, calibrationId, "calibration-certs", file, auth);
        for (StoredDocument old : existing) {
            documentRepository.delete(old);
            fileStorageService.deleteQuietly(old.getFileReference());
        }
        return saved;
    }

    @Transactional
    public StoredDocumentDto uploadEquipmentManual(Long equipmentId, MultipartFile file, Authentication auth) {
        Equipment eq = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + equipmentId));
        assertEquipmentWriteAccess(eq, auth);
        return storeAndSave(eq.getInstitutionId(), TYPE_EQUIPMENT_MANUAL, equipmentId, "equipment-manuals", file, auth);
    }

    @Transactional
    public StoredDocumentDto uploadMaintenanceReport(Long workOrderId, MultipartFile file, Authentication auth) {
        if (resourceAccess.isSystemAdmin(auth)) {
            throw new AccessDeniedException("System Administrators do not have maintenance access");
        }
        WorkOrder wo = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + workOrderId));
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        if (!Objects.equals(wo.getInstitutionId(), institutionId)) {
            throw new AccessDeniedException("Cannot upload report for another institution's work order");
        }
        boolean isManager = resourceAccess.hasAnyRole(auth, "LAB_MANAGER");
        Long userId = resourceAccess.currentUserId(auth);
        if (!isManager && !Objects.equals(wo.getAssignedTechnicianId(), userId)) {
            throw new AccessDeniedException("Only the Lab Manager or assigned Lab Technician can upload a maintenance report");
        }
        return storeAndSave(wo.getInstitutionId(), TYPE_MAINTENANCE_REPORT, workOrderId, "maintenance-reports", file, auth);
    }

    @Transactional(readOnly = true)
    public List<StoredDocumentDto> listDocuments(String entityType, Long entityId, Authentication auth) {
        assertEntityReadAccess(entityType, entityId, auth);
        return documentRepository.findByEntityTypeAndEntityIdOrderByUploadedAtDesc(entityType, entityId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public StoredDocumentDto.SignedLinkDto generateSignedLink(Long documentId, Authentication auth) {
        StoredDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));
        assertEntityReadAccess(doc.getEntityType(), doc.getEntityId(), auth);

        long expiresEpoch = Instant.now().getEpochSecond() + FileStorageService.SIGNED_URL_TTL_SECONDS;
        String path = fileStorageService.generateSignedDownloadPath(doc.getId(), expiresEpoch);
        return StoredDocumentDto.SignedLinkDto.builder()
                .documentId(doc.getId())
                .url(path)
                .filename(doc.getOriginalFilename())
                .contentType(doc.getContentType())
                .expiresAt(LocalDateTime.ofInstant(Instant.ofEpochSecond(expiresEpoch), ZoneId.systemDefault()))
                .build();
    }

    @Transactional
    public void deleteDocument(Long documentId, Authentication auth) {
        StoredDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));
        assertEntityWriteAccess(doc.getEntityType(), doc.getEntityId(), auth);
        String ref = doc.getFileReference();
        documentRepository.delete(doc);
        fileStorageService.deleteQuietly(ref);
    }

    @Transactional(readOnly = true)
    public LoadedFile loadSignedFile(Long documentId, long expires, String sig) {
        if (!fileStorageService.verifySignedDownload(documentId, expires, sig)) {
            throw new AccessDeniedException("This file link is invalid or has expired.");
        }
        StoredDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found: " + documentId));
        Resource resource = fileStorageService.loadAsResource(doc.getFileReference());
        return new LoadedFile(doc, resource);
    }

    private StoredDocumentDto storeAndSave(
            Long institutionId,
            String entityType,
            Long entityId,
            String folder,
            MultipartFile file,
            Authentication auth) {
        FileStorageService.ValidatedFile validated = fileStorageService.validateFile(file);
        String fileReference = fileStorageService.store(folder, validated);
        try {
            StoredDocument doc = new StoredDocument();
            doc.setInstitutionId(institutionId);
            doc.setEntityType(entityType);
            doc.setEntityId(entityId);
            doc.setFileReference(fileReference);
            doc.setOriginalFilename(validated.originalFilename());
            doc.setContentType(validated.contentType());
            doc.setFileSizeBytes((long) validated.bytes().length);
            doc.setUploadedBy(resourceAccess.currentUserId(auth));
            doc.setUploadedAt(LocalDateTime.now());
            return toDto(documentRepository.save(doc));
        } catch (RuntimeException ex) {
            fileStorageService.deleteQuietly(fileReference);
            throw ex;
        }
    }

    private void assertEquipmentWriteAccess(Equipment eq, Authentication auth) {
        if (resourceAccess.isSystemAdmin(auth)) {
            throw new AccessDeniedException("System Administrators do not have maintenance document access");
        }
        if (!resourceAccess.hasAnyRole(auth, "LAB_TECHNICIAN", "LAB_MANAGER", "INSTITUTION_ADMIN")
                || !resourceAccess.canAccessEquipment(eq.getId(), auth)) {
            throw new AccessDeniedException("You do not have permission to upload documents for this equipment");
        }
    }

    private void assertEntityReadAccess(String entityType, Long entityId, Authentication auth) {
        if (TYPE_CALIBRATION_CERT.equals(entityType)) {
            if (resourceAccess.isSystemAdmin(auth)) {
                throw new AccessDeniedException("System Administrators do not have calibration certificate access");
            }
            CalibrationRecord cal = calibrationRepository.findById(entityId)
                    .orElseThrow(() -> new IllegalArgumentException("Calibration record not found: " + entityId));
            if (!resourceAccess.canAccessEquipment(cal.getEquipment().getId(), auth)) {
                throw new AccessDeniedException("Access denied to calibration certificate");
            }
        } else if (TYPE_EQUIPMENT_MANUAL.equals(entityType)) {
            if (!resourceAccess.canAccessEquipment(entityId, auth)) {
                throw new AccessDeniedException("Access denied to equipment manual");
            }
        } else if (TYPE_MAINTENANCE_REPORT.equals(entityType)) {
            if (resourceAccess.isSystemAdmin(auth)) {
                throw new AccessDeniedException("System Administrators do not have maintenance report access");
            }
            WorkOrder wo = workOrderRepository.findById(entityId)
                    .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + entityId));
            Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
            if (!Objects.equals(wo.getInstitutionId(), institutionId)) {
                throw new AccessDeniedException("Access denied to maintenance report");
            }
        } else {
            throw new IllegalArgumentException("Unsupported entityType: " + entityType);
        }
    }

    private void assertEntityWriteAccess(String entityType, Long entityId, Authentication auth) {
        if (TYPE_CALIBRATION_CERT.equals(entityType)) {
            CalibrationRecord cal = calibrationRepository.findById(entityId)
                    .orElseThrow(() -> new IllegalArgumentException("Calibration record not found: " + entityId));
            assertEquipmentWriteAccess(cal.getEquipment(), auth);
        } else if (TYPE_EQUIPMENT_MANUAL.equals(entityType)) {
            Equipment eq = equipmentRepository.findById(entityId)
                    .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + entityId));
            assertEquipmentWriteAccess(eq, auth);
        } else if (TYPE_MAINTENANCE_REPORT.equals(entityType)) {
            if (resourceAccess.isSystemAdmin(auth)) {
                throw new AccessDeniedException("System Administrators do not have maintenance access");
            }
            WorkOrder wo = workOrderRepository.findById(entityId)
                    .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + entityId));
            Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
            if (!Objects.equals(wo.getInstitutionId(), institutionId)
                    || !resourceAccess.hasAnyRole(auth, "LAB_MANAGER", "LAB_TECHNICIAN")) {
                throw new AccessDeniedException("Access denied");
            }
        } else {
            throw new IllegalArgumentException("Unsupported entityType: " + entityType);
        }
    }

    private StoredDocumentDto toDto(StoredDocument doc) {
        String uploader = userRepository.findById(doc.getUploadedBy())
                .map(u -> (u.getFullName() != null && !u.getFullName().isBlank()) ? u.getFullName() : u.getEmail())
                .orElse("User #" + doc.getUploadedBy());
        return StoredDocumentDto.builder()
                .id(doc.getId())
                .institutionId(doc.getInstitutionId())
                .entityType(doc.getEntityType())
                .entityId(doc.getEntityId())
                .originalFilename(doc.getOriginalFilename())
                .contentType(doc.getContentType())
                .fileSizeBytes(doc.getFileSizeBytes())
                .uploadedBy(doc.getUploadedBy())
                .uploadedByName(uploader)
                .uploadedAt(doc.getUploadedAt())
                .build();
    }

    public record LoadedFile(StoredDocument document, Resource resource) {}
}
