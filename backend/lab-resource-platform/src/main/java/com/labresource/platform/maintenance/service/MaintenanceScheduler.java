package com.labresource.platform.maintenance.service;

import com.labresource.platform.calibration.service.CalibrationTrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class MaintenanceScheduler {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceScheduler.class);
    private final PreventiveScheduleService scheduleService;
    private final CalibrationTrackingService calibrationTrackingService;

    public MaintenanceScheduler(
            PreventiveScheduleService scheduleService,
            CalibrationTrackingService calibrationTrackingService) {
        this.scheduleService = scheduleService;
        this.calibrationTrackingService = calibrationTrackingService;
    }

    /** Daily at 1:00 AM: generate PREVENTIVE work orders due within 7 days. */
    @Scheduled(cron = "0 0 1 * * *")
    public void runDailyPreventiveCheck() {
        try {
            int created = scheduleService.generateDuePreventiveWorkOrders();
            if (created > 0) {
                log.info("Generated {} preventive maintenance work order(s)", created);
            }
        } catch (Exception ex) {
            log.error("Failed during daily preventive maintenance schedule check", ex);
        }
    }

    /** Daily at 1:15 AM: generate CALIBRATION work orders for due-soon or expired equipment. */
    @Scheduled(cron = "0 15 1 * * *")
    public void runDailyCalibrationCheck() {
        try {
            int created = calibrationTrackingService.generateDueCalibrationWorkOrders();
            if (created > 0) {
                log.info("Generated {} calibration work order(s)", created);
            }
        } catch (Exception ex) {
            log.error("Failed during daily calibration renewal check", ex);
        }
    }
}

