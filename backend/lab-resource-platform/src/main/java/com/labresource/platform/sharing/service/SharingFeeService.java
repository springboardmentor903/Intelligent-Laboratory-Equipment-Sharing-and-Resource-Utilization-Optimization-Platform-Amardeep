package com.labresource.platform.sharing.service;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

@Service
public class SharingFeeService {

    public BigDecimal calculateEstimatedFee(LocalDateTime start, LocalDateTime end, BigDecimal feePerHour) {
        if (feePerHour == null || start == null || end == null || !end.isAfter(start)) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal fee = feePerHour.multiply(BigDecimal.valueOf(minutes)).divide(BigDecimal.valueOf(60), 10, RoundingMode.HALF_UP);
        return fee.setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal calculateActualFee(long bookedMinutes, long usedMinutes, BigDecimal feePerHour) {
        if (feePerHour == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal denominator = BigDecimal.valueOf(Math.max(1L, bookedMinutes));
        BigDecimal actual = feePerHour.multiply(BigDecimal.valueOf(usedMinutes)).divide(BigDecimal.valueOf(60), 10, RoundingMode.HALF_UP);
        return actual.setScale(2, RoundingMode.HALF_UP);
    }
}
