package com.labresource.platform.equipment.repository;

import com.labresource.platform.equipment.entity.EquipmentSpecification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EquipmentSpecificationRepository extends JpaRepository<EquipmentSpecification, Long> {
    List<EquipmentSpecification> findByEquipmentId(Long equipmentId);
}
