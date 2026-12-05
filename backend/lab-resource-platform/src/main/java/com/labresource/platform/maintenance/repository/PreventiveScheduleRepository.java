package com.labresource.platform.maintenance.repository;

import com.labresource.platform.maintenance.entity.PreventiveSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface PreventiveScheduleRepository extends JpaRepository<PreventiveSchedule, Long> {
    List<PreventiveSchedule> findByInstitutionIdOrderByNextDueDateAsc(Long institutionId);
    List<PreventiveSchedule> findByEquipmentIdOrderByNextDueDateAsc(Long equipmentId);
    List<PreventiveSchedule> findByActiveTrueAndNextDueDateLessThanEqual(LocalDate threshold);
}

