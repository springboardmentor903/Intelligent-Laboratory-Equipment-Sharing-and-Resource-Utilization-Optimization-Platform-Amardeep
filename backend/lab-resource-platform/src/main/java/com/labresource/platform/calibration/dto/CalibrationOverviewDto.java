package com.labresource.platform.calibration.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
public class CalibrationOverviewDto {
    private Long equipmentId;
    private String equipmentName;
    private String assetTag;
    private Long institutionId;
    private Long departmentId;
    private String departmentName;
    private Long latestCalibrationId;
    private LocalDate latestCalibrationDate;
    private LocalDate nextDueDate;
    private Long daysUntilDue;
    private String calibrationState; // VALID, DUE_SOON, EXPIRED, NONE
    private String latestResult;
    private Long activeCalibrationWorkOrderId;
    private String activeCalibrationWorkOrderNumber;

    @Data
    @Builder
    public static class PageResponse {
        private List<CalibrationOverviewDto> content;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }
}
