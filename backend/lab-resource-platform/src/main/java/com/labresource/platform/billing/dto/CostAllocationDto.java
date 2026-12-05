package com.labresource.platform.billing.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

public class CostAllocationDto {

    @Data
    @Builder
    public static class EquipmentCostDto {
        private Long equipmentId;
        private String equipmentName;
        private String assetTag;
        private Long departmentId;
        private String departmentName;
        private double usageHours;
        private BigDecimal internalCost;
        private BigDecimal externalCost;
        private BigDecimal unassignedCost;
        private BigDecimal totalUsageCost;
        private BigDecimal maintenanceCost;
    }

    @Data
    @Builder
    public static class DepartmentAllocationItemDto {
        private Long departmentId;
        private String departmentName;
        private BigDecimal internalCost;
        private BigDecimal externalCost;
        private BigDecimal totalCost;
        private double percentageShare;
    }

    @Data
    @Builder
    public static class DepartmentAllocationResponseDto {
        private List<DepartmentAllocationItemDto> items;
        private BigDecimal unallocatedCost;
        private BigDecimal grandTotalCost;
    }
}
