package com.labresource.platform.sharing.repository;

import com.labresource.platform.sharing.entity.SharingAgreement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SharingAgreementRepository extends JpaRepository<SharingAgreement, Long> {

    List<SharingAgreement> findByPartnerInstitutionIdOrderByCreatedAtDesc(Long partnerInstitutionId);

    List<SharingAgreement> findByOwnerInstitutionIdOrderByCreatedAtDesc(Long ownerInstitutionId);

    List<SharingAgreement> findByEquipmentIdOrderByCreatedAtDesc(Long equipmentId);

    List<SharingAgreement> findByEquipmentIdAndStatus(Long equipmentId, String status);

    Optional<SharingAgreement> findByRequestId(Long requestId);

    List<SharingAgreement> findByPartnerInstitutionIdAndStatus(Long partnerInstitutionId, String status);
}
