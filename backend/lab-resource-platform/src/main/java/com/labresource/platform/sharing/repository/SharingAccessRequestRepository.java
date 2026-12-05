package com.labresource.platform.sharing.repository;

import com.labresource.platform.sharing.entity.SharingAccessRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SharingAccessRequestRepository extends JpaRepository<SharingAccessRequest, Long> {

    List<SharingAccessRequest> findByRequesterUserIdOrderByCreatedAtDesc(Long requesterUserId);

    List<SharingAccessRequest> findByRequesterUserIdInOrderByCreatedAtDesc(List<Long> requesterUserIds);

    List<SharingAccessRequest> findByRequestingInstitutionIdOrderByCreatedAtDesc(Long requestingInstitutionId);

    List<SharingAccessRequest> findByEquipmentIdOrderByCreatedAtDesc(Long equipmentId);

    List<SharingAccessRequest> findByEquipmentIdAndStatusInOrderByCreatedAtDesc(Long equipmentId, List<String> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SharingAccessRequest r where r.id = :id")
    Optional<SharingAccessRequest> findByIdForUpdate(@Param("id") Long id);

    @Query("select count(r) from SharingAccessRequest r where r.equipmentId = :equipmentId and r.requesterUserId = :userId and r.status in :statuses and r.startDate <= :endDate and r.endDate >= :startDate")
    long countOpenOverlaps(@Param("equipmentId") Long equipmentId,
                          @Param("userId") Long userId,
                          @Param("startDate") LocalDate startDate,
                          @Param("endDate") LocalDate endDate,
                          @Param("statuses") List<String> statuses);
}
