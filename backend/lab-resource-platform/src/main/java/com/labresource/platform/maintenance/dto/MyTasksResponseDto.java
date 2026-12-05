package com.labresource.platform.maintenance.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class MyTasksResponseDto {
    private Map<String, Long> statusCounts;
    private long overdueCount;
    private long totalElements;
    private int page;
    private int size;
    private List<WorkOrderDto> overdue;
    private List<WorkOrderDto> today;
    private List<WorkOrderDto> thisWeek;
    private List<WorkOrderDto> later;
}
