package com.labresource.platform.billing.service;

import com.labresource.platform.billing.repository.DepartmentBudgetRepository;
import com.labresource.platform.billing.repository.UsageChargeRepository;
import com.labresource.platform.institution.entity.Department;
import com.labresource.platform.institution.repository.DepartmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BudgetServiceTests {

    @Mock private DepartmentBudgetRepository budgetRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private UsageChargeRepository chargeRepository;

    private BudgetService service;

    @BeforeEach
    void setUp() {
        service = new BudgetService(budgetRepository, departmentRepository, chargeRepository, 1);
    }

    @Test
    void calculatesBudgetStatusesCorrectly() {
        assertEquals("NO_BUDGET", service.calculateBudgetStatus(null, BigDecimal.TEN));
        assertEquals("OK", service.calculateBudgetStatus(new BigDecimal("1000.00"), new BigDecimal("500.00")));
        assertEquals("WARNING", service.calculateBudgetStatus(new BigDecimal("1000.00"), new BigDecimal("800.00")));
        assertEquals("EXCEEDED", service.calculateBudgetStatus(new BigDecimal("1000.00"), new BigDecimal("1050.00")));
    }

    @Test
    void preventsDuplicateBudgetForSameDepartmentAndFiscalYear() {
        Department dept = new Department();
        dept.setId(4L);
        dept.setInstitutionId(1L);

        when(departmentRepository.findById(4L)).thenReturn(Optional.of(dept));
        when(budgetRepository.existsByDepartmentIdAndFiscalYear(4L, 2026)).thenReturn(true);

        assertThrows(IllegalStateException.class,
                () -> service.createBudget(1L, 4L, 2026, new BigDecimal("5000.00"), "FY26", 1L));
    }
}
