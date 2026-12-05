package com.labresource.platform.maintenance.repository;

import com.labresource.platform.maintenance.entity.WorkOrderServiceLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkOrderServiceLogRepository extends JpaRepository<WorkOrderServiceLog, Long> {
    List<WorkOrderServiceLog> findByWorkOrderIdOrderByCreatedAtAsc(Long workOrderId);
}

