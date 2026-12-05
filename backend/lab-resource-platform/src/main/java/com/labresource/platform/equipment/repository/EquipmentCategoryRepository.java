package com.labresource.platform.equipment.repository;

import com.labresource.platform.equipment.entity.EquipmentCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EquipmentCategoryRepository extends JpaRepository<EquipmentCategory, Long> {
    Optional<EquipmentCategory> findByNameIgnoreCase(String name);
}
