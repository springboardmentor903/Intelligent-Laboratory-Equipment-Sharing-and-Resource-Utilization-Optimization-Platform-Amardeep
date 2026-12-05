package com.labresource.platform.maintenance.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;

@Data
@Builder
public class TechnicianWorkloadDto {
    private Long technicianId;
    private String fullName;
    private String email;
    private long activeTaskCount;
    private long inProgressTaskCount;
    private long overdueTaskCount;
    private LocalDate nextScheduledDate;
}
