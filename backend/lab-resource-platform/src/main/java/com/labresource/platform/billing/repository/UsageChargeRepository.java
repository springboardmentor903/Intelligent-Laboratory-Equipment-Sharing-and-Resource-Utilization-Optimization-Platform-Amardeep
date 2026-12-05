package com.labresource.platform.billing.repository;

import com.labresource.platform.billing.entity.UsageCharge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UsageChargeRepository extends JpaRepository<UsageCharge, Long> {
    Optional<UsageCharge> findByBookingId(Long bookingId);
    boolean existsByBookingId(Long bookingId);
    List<UsageCharge> findByUserIdOrderByUsageDateDesc(Long userId);
    List<UsageCharge> findByEquipmentInstitutionIdOrderByUsageDateDesc(Long institutionId);
    List<UsageCharge> findByInvoiceIdOrderByUsageDateAsc(Long invoiceId);
}
