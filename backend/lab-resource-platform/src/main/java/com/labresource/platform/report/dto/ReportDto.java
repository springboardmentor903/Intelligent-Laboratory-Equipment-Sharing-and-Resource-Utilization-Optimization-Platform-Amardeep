package com.labresource.platform.report.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class ReportDto {

    @Data
    @Builder
    public static class Metadata {
        private String type;
        private String title;
        private String description;
        private List<String> supportedFilters;
    }

    @Data
    @Builder
    public static class ReportTable {
        private String sheetName;
        private String title;
        private List<String> columns;
        private List<List<Object>> rows;
        private Map<String, Object> totals;
    }

    @Data
    @Builder
    public static class ChartPoint {
        private String label;
        private double value;
        private Double secondaryValue;
    }

    @Data
    @Builder
    public static class Preview {
        private String type;
        private String title;
        private LocalDateTime generatedAt;
        private Map<String, String> appliedFilters;
        private List<ReportTable> tables;
        private List<ChartPoint> chartData;
    }
}
