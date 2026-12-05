package com.labresource.platform.storage.controller;

import com.labresource.platform.storage.dto.StoredDocumentDto;
import com.labresource.platform.storage.service.DocumentManagementService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/storage")
public class StorageController {

    private final DocumentManagementService documentService;

    public StorageController(DocumentManagementService documentService) {
        this.documentService = documentService;
    }

    @PostMapping(value = "/calibration/{calibrationId}/certificate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_TECHNICIAN', 'LAB_MANAGER', 'INSTITUTION_ADMIN')")
    public ResponseEntity<StoredDocumentDto> uploadCalibrationCertificate(
            @PathVariable Long calibrationId,
            @RequestParam("file") MultipartFile file,
            Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.uploadCalibrationCertificate(calibrationId, file, auth));
    }

    @PostMapping(value = "/equipment/{equipmentId}/manual", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_TECHNICIAN', 'LAB_MANAGER', 'INSTITUTION_ADMIN')")
    public ResponseEntity<StoredDocumentDto> uploadEquipmentManual(
            @PathVariable Long equipmentId,
            @RequestParam("file") MultipartFile file,
            Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.uploadEquipmentManual(equipmentId, file, auth));
    }

    @PostMapping(value = "/work-orders/{workOrderId}/report", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_TECHNICIAN', 'LAB_MANAGER')")
    public ResponseEntity<StoredDocumentDto> uploadMaintenanceReport(
            @PathVariable Long workOrderId,
            @RequestParam("file") MultipartFile file,
            Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.uploadMaintenanceReport(workOrderId, file, auth));
    }

    @GetMapping("/documents")
    public ResponseEntity<List<StoredDocumentDto>> listDocuments(
            @RequestParam String entityType,
            @RequestParam Long entityId,
            Authentication auth) {
        return ResponseEntity.ok(documentService.listDocuments(entityType, entityId, auth));
    }

    @GetMapping("/documents/{id}/link")
    public ResponseEntity<StoredDocumentDto.SignedLinkDto> getSignedLink(
            @PathVariable Long id,
            Authentication auth) {
        return ResponseEntity.ok(documentService.generateSignedLink(id, auth));
    }

    @DeleteMapping("/documents/{id}")
    public ResponseEntity<Void> deleteDocument(@PathVariable Long id, Authentication auth) {
        documentService.deleteDocument(id, auth);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/files/{id}")
    public ResponseEntity<Resource> downloadSignedFile(
            @PathVariable Long id,
            @RequestParam long expires,
            @RequestParam String sig) {
        DocumentManagementService.LoadedFile loaded = documentService.loadSignedFile(id, expires, sig);
        String filename = loaded.document().getOriginalFilename().replace("\"", "");
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.document().getContentType()))
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store, max-age=0")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(loaded.resource());
    }
}
