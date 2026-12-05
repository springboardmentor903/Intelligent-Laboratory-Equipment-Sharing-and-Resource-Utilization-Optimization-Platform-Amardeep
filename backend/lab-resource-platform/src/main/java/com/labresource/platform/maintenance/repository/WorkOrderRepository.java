package com.labresource.platform.maintenance.repository;

import com.labresource.platform.maintenance.entity.WorkOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from WorkOrder w where w.id = :id")
    Optional<WorkOrder> findByIdForUpdate(@Param("id") Long id);

    List<WorkOrder> findByInstitutionIdOrderByCreatedAtDesc(Long institutionId);

    List<WorkOrder> findByEquipmentIdOrderByCreatedAtDesc(Long equipmentId);

    List<WorkOrder> findByAssignedTechnicianIdOrderByCreatedAtDesc(Long technicianId);

    long countByWorkOrderNumberStartingWith(String prefix);

    boolean existsByScheduleIdAndStatusIn(Long scheduleId, List<String> statuses);

    boolean existsByEquipmentIdAndTypeAndStatusIn(Long equipmentId, String type, List<String> statuses);

    List<WorkOrder> findByInstitutionIdAndTypeAndStatusIn(Long institutionId, String type, List<String> statuses);

    List<WorkOrder> findByEquipmentIdAndTypeAndStatusIn(Long equipmentId, String type, List<String> statuses);

    boolean existsByEquipmentIdAndStatusAndIdNot(Long equipmentId, String status, Long id);

    List<WorkOrder> findByEquipmentIdAndStatusOrderByDowntimeEndDesc(Long equipmentId, String status);

    @Query("""
        SELECT w.assignedTechnicianId,
               SUM(CASE WHEN w.status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS') THEN 1 ELSE 0 END),
               SUM(CASE WHEN w.status = 'IN_PROGRESS' THEN 1 ELSE 0 END),
               SUM(CASE WHEN w.status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS') AND w.scheduledDate < :today THEN 1 ELSE 0 END),
               MIN(CASE WHEN w.status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS') AND w.scheduledDate >= :today THEN w.scheduledDate ELSE NULL END)
        FROM WorkOrder w
        WHERE w.institutionId = :institutionId AND w.assignedTechnicianId IS NOT NULL
        GROUP BY w.assignedTechnicianId
        """)
    List<Object[]> findTechnicianWorkloadsByInstitution(@Param("institutionId") Long institutionId, @Param("today") LocalDate today);
}

