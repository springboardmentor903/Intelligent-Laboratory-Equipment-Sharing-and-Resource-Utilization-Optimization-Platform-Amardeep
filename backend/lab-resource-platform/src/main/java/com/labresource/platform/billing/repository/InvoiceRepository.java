package com.labresource.platform.billing.repository;

import com.labresource.platform.billing.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    long countByInvoiceNumberStartingWith(String prefix);
    List<Invoice> findByIssuingInstitutionIdOrderByCreatedAtDesc(Long institutionId);
    List<Invoice> findByRecipientInstitutionIdOrderByCreatedAtDesc(Long institutionId);
    List<Invoice> findByRecipientDepartmentIdOrderByCreatedAtDesc(Long departmentId);
}
