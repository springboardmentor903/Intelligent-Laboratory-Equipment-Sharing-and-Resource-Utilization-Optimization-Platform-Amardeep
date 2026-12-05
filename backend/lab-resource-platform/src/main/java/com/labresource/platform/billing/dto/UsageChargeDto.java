package com.labresource.platform.billing.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class UsageChargeDto {
    private Long id;
    private Long bookingId;
    private Long equipmentId;
    private String equipmentName;
    private String assetTag;
    private Long equipmentInstitutionId;
    private Long userId;
    private String userName;
    private Long userInstitutionId;
    private String userInstitutionName;
    private Long departmentId;
    private String departmentName;
    private String chargeType;
    private Long actualMinutes;
    private BigDecimal hourlyRateSnapshot;
    private BigDecimal amount;
    private String status;
    private Long invoiceId;
    private LocalDateTime usageDate;
    private LocalDateTime createdAt;

    @Data
    @Builder
    public static class PageResponse {
        private List<UsageChargeDto> content;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
        private BigDecimal totalAmount;
        private long totalMinutes;
    }
}
