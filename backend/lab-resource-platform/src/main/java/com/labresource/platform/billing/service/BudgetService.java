package com.labresource.platform.billing.service;

import com.labresource.platform.billing.dto.DepartmentBudgetDto;
import com.labresource.platform.billing.entity.DepartmentBudget;
import com.labresource.platform.billing.entity.UsageCharge;
import com.labresource.platform.billing.repository.DepartmentBudgetRepository;
import com.labresource.platform.billing.repository.UsageChargeRepository;
import com.labresource.platform.institution.entity.Department;
import com.labresource.platform.institution.repository.DepartmentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class BudgetService {

    private final DepartmentBudgetRepository budgetRepository;
    private final DepartmentRepository departmentRepository;
    private final UsageChargeRepository chargeRepository;
    private final int fiscalYearStartMonth;

    public BudgetService(
            DepartmentBudgetRepository budgetRepository,
            DepartmentRepository departmentRepository,
            UsageChargeRepository chargeRepository,
            @Value("${app.billing.fiscal-year-start-month:1}") int fiscalYearStartMonth) {
        this.budgetRepository = budgetRepository;
        this.departmentRepository = departmentRepository;
        this.chargeRepository = chargeRepository;
        this.fiscalYearStartMonth = (fiscalYearStartMonth >= 1 && fiscalYearStartMonth <= 12) ? fiscalYearStartMonth : 1;
    }

    @Transactional
    public DepartmentBudgetDto createBudget(
            Long institutionId, Long departmentId, Integer fiscalYear, BigDecimal allocatedAmount, String notes, Long actorId) {
        if (departmentId == null || fiscalYear == null) {
            throw new IllegalArgumentException("Department ID and fiscal year are required");
        }
        if (allocatedAmount == null || allocatedAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Allocated amount must be non-negative");
        }
        Department dept = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new IllegalArgumentException("Department not found: " + departmentId));
        if (!Objects.equals(dept.getInstitutionId(), institutionId)) {
            throw new SecurityException("Cannot manage budget for another institution's department");
        }
        if (budgetRepository.existsByDepartmentIdAndFiscalYear(departmentId, fiscalYear)) {
            throw new IllegalStateException("A budget already exists for this department and fiscal year");
        }

        DepartmentBudget budget = new DepartmentBudget();
        budget.setInstitutionId(institutionId);
        budget.setDepartmentId(departmentId);
        budget.setFiscalYear(fiscalYear);
        budget.setAllocatedAmount(allocatedAmount.setScale(2, RoundingMode.HALF_UP));
        budget.setNotes(notes);
        budget.setCreatedBy(actorId);
        budget.setCreatedAt(LocalDateTime.now());
        budget.setUpdatedAt(LocalDateTime.now());
        DepartmentBudget saved = budgetRepository.save(budget);
        return buildDto(dept, saved, fiscalYear);
    }

    @Transactional
    public DepartmentBudgetDto updateBudget(
            Long budgetId, Long institutionId, BigDecimal allocatedAmount, String notes) {
        if (allocatedAmount == null || allocatedAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Allocated amount must be non-negative");
        }
        DepartmentBudget budget = budgetRepository.findById(budgetId)
                .orElseThrow(() -> new IllegalArgumentException("Budget not found: " + budgetId));
        if (!Objects.equals(budget.getInstitutionId(), institutionId)) {
            throw new SecurityException("Cannot update budget for another institution");
        }
        budget.setAllocatedAmount(allocatedAmount.setScale(2, RoundingMode.HALF_UP));
        if (notes != null) budget.setNotes(notes);
        budget.setUpdatedAt(LocalDateTime.now());
        DepartmentBudget saved = budgetRepository.save(budget);
        Department dept = departmentRepository.findById(saved.getDepartmentId()).orElse(null);
        return buildDto(dept, saved, saved.getFiscalYear());
    }

    @Transactional(readOnly = true)
    public List<DepartmentBudgetDto> listBudgets(Long institutionId, Integer fiscalYear, Long departmentIdFilter) {
        int fy = fiscalYear != null ? fiscalYear : LocalDate.now().getYear();
        List<Department> departments = departmentRepository.findAll().stream()
                .filter(d -> institutionId == null || Objects.equals(institutionId, d.getInstitutionId()))
                .filter(d -> departmentIdFilter == null || Objects.equals(departmentIdFilter, d.getId()))
                .toList();

        Map<Long, DepartmentBudget> budgetByDept = new HashMap<>();
        if (institutionId != null) {
            for (DepartmentBudget b : budgetRepository.findByInstitutionIdAndFiscalYear(institutionId, fy)) {
                budgetByDept.put(b.getDepartmentId(), b);
            }
        }

        List<DepartmentBudgetDto> result = new ArrayList<>();
        for (Department d : departments) {
            result.add(buildDto(d, budgetByDept.get(d.getId()), fy));
        }
        return result;
    }

    public String calculateBudgetStatus(BigDecimal allocated, BigDecimal spent) {
        if (allocated == null) return "NO_BUDGET";
        if (allocated.compareTo(BigDecimal.ZERO) == 0) {
            return spent.compareTo(BigDecimal.ZERO) > 0 ? "EXCEEDED" : "OK";
        }
        double pct = spent.multiply(BigDecimal.valueOf(100)).divide(allocated, 4, RoundingMode.HALF_UP).doubleValue();
        if (pct > 100.0) return "EXCEEDED";
        if (pct >= 80.0) return "WARNING";
        return "OK";
    }

    private DepartmentBudgetDto buildDto(Department dept, DepartmentBudget budget, int fiscalYear) {
        LocalDate fyStart = LocalDate.of(fiscalYear, fiscalYearStartMonth, 1);
        LocalDate fyEnd = fyStart.plusYears(1).minusDays(1);
        LocalDateTime startDt = fyStart.atStartOfDay();
        LocalDateTime endDt = fyEnd.plusDays(1).atStartOfDay();

        Long deptId = dept != null ? dept.getId() : (budget != null ? budget.getDepartmentId() : null);
        Long instId = dept != null ? dept.getInstitutionId() : (budget != null ? budget.getInstitutionId() : null);

        BigDecimal spent = (instId != null ? chargeRepository.findByEquipmentInstitutionIdOrderByUsageDateDesc(instId) : Collections.<UsageCharge>emptyList())
                .stream()
                .filter(c -> Objects.equals(deptId, c.getDepartmentId()))
                .filter(c -> !c.getUsageDate().isBefore(startDt) && c.getUsageDate().isBefore(endDt))
                .map(UsageCharge::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal allocated = budget != null ? budget.getAllocatedAmount() : null;
        BigDecimal remaining = allocated != null ? allocated.subtract(spent).setScale(2, RoundingMode.HALF_UP) : null;
        double utilPct = (allocated != null && allocated.compareTo(BigDecimal.ZERO) > 0)
                ? spent.multiply(BigDecimal.valueOf(100)).divide(allocated, 2, RoundingMode.HALF_UP).doubleValue()
                : 0.0;
        String status = calculateBudgetStatus(allocated, spent);

        return DepartmentBudgetDto.builder()
                .id(budget != null ? budget.getId() : null)
                .institutionId(instId)
                .departmentId(deptId)
                .departmentName(dept != null ? dept.getName() : "Department #" + deptId)
                .fiscalYear(fiscalYear)
                .fiscalYearStart(fyStart)
                .fiscalYearEnd(fyEnd)
                .allocatedAmount(allocated)
                .spentAmount(spent)
                .remainingAmount(remaining)
                .utilizationPercent(utilPct)
                .status(status)
                .notes(budget != null ? budget.getNotes() : null)
                .updatedAt(budget != null ? budget.getUpdatedAt() : null)
                .build();
    }
}
