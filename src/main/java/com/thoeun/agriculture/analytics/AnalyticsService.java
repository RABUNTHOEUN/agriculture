package com.thoeun.agriculture.analytics;

import com.thoeun.agriculture.equipment.Equipment;
import com.thoeun.agriculture.equipment.EquipmentRepository;
import com.thoeun.agriculture.finance.Invoice;
import com.thoeun.agriculture.finance.InvoiceRepository;
import com.thoeun.agriculture.iot.model.IotEnums;
import com.thoeun.agriculture.iot.repository.AlertRepository;
import com.thoeun.agriculture.iot.repository.IotDeviceRepository;
import com.thoeun.agriculture.livestockcare.VaccinationRepository;
import com.thoeun.agriculture.models.Crop;
import com.thoeun.agriculture.models.Inventory;
import com.thoeun.agriculture.repository.CropRepository;
import com.thoeun.agriculture.repository.ExpensesRepository;
import com.thoeun.agriculture.repository.FarmRepository;
import com.thoeun.agriculture.repository.FieldRepository;
import com.thoeun.agriculture.repository.InventoryRepository;
import com.thoeun.agriculture.repository.LivestockRepository;
import com.thoeun.agriculture.repository.RevenueRepository;
import com.thoeun.agriculture.repository.SalesRepository;
import com.thoeun.agriculture.workforce.WorkAssignment;
import com.thoeun.agriculture.workforce.WorkAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Figures and rule-based insights for the analytics page. Everything is read through the JPA
 * repositories, so it stays inside the organization being worked in (the tenant filter).
 * Insights are codes with parameters; the dashboard words them in the user's language.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    public enum Severity { INFO, WARNING, CRITICAL, GOOD }

    public record Insight(String code, Severity severity, Map<String, Object> params, String href) {
    }

    public record Overview(Map<String, Object> figures, List<Insight> insights, Instant generatedAt) {
    }

    private final FarmRepository farms;
    private final FieldRepository fields;
    private final CropRepository crops;
    private final SalesRepository sales;
    private final RevenueRepository revenue;
    private final ExpensesRepository expenses;
    private final InventoryRepository inventory;
    private final LivestockRepository livestock;
    private final VaccinationRepository vaccinations;
    private final InvoiceRepository invoices;
    private final EquipmentRepository equipment;
    private final WorkAssignmentRepository tasks;
    private final AlertRepository alerts;
    private final IotDeviceRepository devices;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Overview overview() {
        LocalDate today = LocalDate.now(clock);
        LocalDate yearStart = today.withDayOfYear(1);
        LocalDate lastYearStart = yearStart.minusYears(1);
        LocalDate lastYearToday = today.minusYears(1);
        List<Insight> insights = new ArrayList<>();
        Map<String, Object> figures = new LinkedHashMap<>();

        // Money, year to date vs the same period last year
        BigDecimal income = sum(sales.findAll(), s -> between(s.getSaleDate(), yearStart, today) ? s.getRevenue() : null)
                .add(sum(revenue.findAll(), r -> between(r.getRevenueDate(), yearStart, today) ? r.getRevenueAmount() : null));
        List<com.thoeun.agriculture.models.Expenses> allExpenses = expenses.findAll();
        BigDecimal spent = sum(allExpenses, e -> between(e.getExpenseDate(), yearStart, today) ? e.getAmount() : null);
        BigDecimal spentLastYear = sum(allExpenses, e -> between(e.getExpenseDate(), lastYearStart, lastYearToday) ? e.getAmount() : null);
        figures.put("farms", farms.count());
        figures.put("fields", fields.count());
        figures.put("incomeYtd", income);
        figures.put("expensesYtd", spent);
        figures.put("netYtd", income.subtract(spent));
        figures.put("expensesSamePeriodLastYear", spentLastYear);
        if (income.subtract(spent).signum() < 0 && spent.signum() > 0) {
            insights.add(new Insight("LOSS_YTD", Severity.WARNING, Map.of("amount", spent.subtract(income)), "/dashboard/reports"));
        }
        if (spentLastYear.signum() > 0) {
            long change = spent.subtract(spentLastYear).multiply(BigDecimal.valueOf(100)).divide(spentLastYear, 0, java.math.RoundingMode.HALF_UP).longValue();
            figures.put("expensesChangePercent", change);
            if (change >= 20) {
                insights.add(new Insight("EXPENSES_UP", Severity.WARNING, Map.of("percent", change), "/dashboard/reports"));
            }
        }

        // Crops: harvested cycles well below what was expected
        List<Crop> allCrops = crops.findAll();
        figures.put("cropCyclesThisYear", allCrops.stream().filter(c -> !c.getPlantingDate().isBefore(yearStart)).count());
        for (Crop crop : allCrops) {
            if (crop.getStatus() == Crop.CropStatus.HARVESTED && crop.getExpectedYield() != null && crop.getActualYield() != null
                    && crop.getExpectedYield().signum() > 0) {
                long percent = crop.getActualYield().multiply(BigDecimal.valueOf(100)).divide(crop.getExpectedYield(), 0, java.math.RoundingMode.HALF_UP).longValue();
                if (percent < 80 && crop.getHarvestDate() != null && !crop.getHarvestDate().isBefore(today.minusYears(1))) {
                    insights.add(new Insight("YIELD_GAP", Severity.WARNING,
                            Map.of("crop", crop.getCropName() + (crop.getSeason() != null ? " · " + crop.getSeason() : ""), "percent", percent),
                            "/dashboard/crop-cycles/" + crop.getCropId()));
                }
            }
        }
        long growing = allCrops.stream().filter(c -> c.getStatus() == Crop.CropStatus.GROWING || c.getStatus() == Crop.CropStatus.PLANTED).count();
        figures.put("cropsInGround", growing);

        // Stock
        List<Inventory> low = inventory.findAll().stream()
                .filter(i -> i.getReorderLevel() != null && i.getQuantity().compareTo(i.getReorderLevel()) <= 0).toList();
        figures.put("lowStockItems", low.size());
        if (!low.isEmpty()) {
            insights.add(new Insight("LOW_STOCK", low.stream().anyMatch(i -> i.getQuantity().signum() == 0) ? Severity.CRITICAL : Severity.WARNING,
                    Map.of("count", low.size(), "items", String.join(", ", low.stream().limit(3).map(Inventory::getProductName).toList())), "/dashboard/inventory"));
        }

        // Receivables
        List<Invoice> overdue = invoices.findAll().stream()
                .filter(i -> (i.getStatus() == Invoice.InvoiceStatus.SENT || i.getStatus() == Invoice.InvoiceStatus.PARTIALLY_PAID)
                        && i.getDueDate() != null && i.getDueDate().isBefore(today) && i.getBalanceDue().signum() > 0).toList();
        BigDecimal owed = sum(overdue, Invoice::getBalanceDue);
        figures.put("overdueInvoices", overdue.size());
        figures.put("overdueAmount", owed);
        if (!overdue.isEmpty()) {
            insights.add(new Insight("OVERDUE_INVOICES", Severity.CRITICAL, Map.of("count", overdue.size(), "amount", owed), "/dashboard/reports?tab=financial"));
        }

        // Animals
        figures.put("animals", livestock.count());
        long vaccinationsDue = vaccinations.findAll().stream()
                .filter(v -> v.getNextDueDate() != null && !v.getNextDueDate().isAfter(today.plusDays(14))).count();
        figures.put("vaccinationsDue", vaccinationsDue);
        if (vaccinationsDue > 0) {
            insights.add(new Insight("VACCINATIONS_DUE", Severity.WARNING, Map.of("count", vaccinationsDue), "/dashboard/vaccinations"));
        }

        // Machinery and tasks
        long serviceDue = equipment.findAll().stream()
                .filter(e -> e.getStatus() != Equipment.EquipmentStatus.RETIRED && e.getNextServiceDate() != null && !e.getNextServiceDate().isAfter(today.plusDays(14)))
                .count();
        figures.put("machinesDueForService", serviceDue);
        if (serviceDue > 0) {
            insights.add(new Insight("SERVICE_DUE", Severity.WARNING, Map.of("count", serviceDue), "/dashboard/equipment"));
        }
        long overdueTasks = tasks.findAll().stream()
                .filter(t -> (t.getStatus() == WorkAssignment.TaskStatus.TODO || t.getStatus() == WorkAssignment.TaskStatus.IN_PROGRESS)
                        && t.getDueDate() != null && t.getDueDate().isBefore(today)).count();
        figures.put("overdueTasks", overdueTasks);
        if (overdueTasks > 0) {
            insights.add(new Insight("OVERDUE_TASKS", Severity.WARNING, Map.of("count", overdueTasks), "/dashboard/work-assignments"));
        }

        // Sensors
        var openAlerts = alerts.findByStatusInOrderByCreatedAtDesc(List.of(IotEnums.AlertStatus.OPEN));
        long critical = openAlerts.stream().filter(a -> a.getSeverity() == IotEnums.Severity.CRITICAL).count();
        figures.put("openSensorAlerts", openAlerts.size());
        if (!openAlerts.isEmpty()) {
            insights.add(new Insight("OPEN_ALERTS", critical > 0 ? Severity.CRITICAL : Severity.WARNING,
                    Map.of("count", openAlerts.size(), "critical", critical), "/dashboard/alerts"));
        }
        Instant staleBefore = clock.instant().minus(1, ChronoUnit.DAYS);
        long silent = devices.findAll().stream()
                .filter(d -> d.isEnabled() && (d.getLastSeenAt() == null || d.getLastSeenAt().isBefore(staleBefore))).count();
        figures.put("silentDevices", silent);
        if (silent > 0) {
            insights.add(new Insight("SILENT_DEVICES", Severity.INFO, Map.of("count", silent), "/dashboard/devices"));
        }

        if (insights.isEmpty()) {
            insights.add(new Insight("ALL_GOOD", Severity.GOOD, Map.of(), null));
        }
        insights.sort((a, b) -> Integer.compare(rank(a.severity()), rank(b.severity())));
        return new Overview(figures, insights, clock.instant());
    }

    private static int rank(Severity severity) {
        return switch (severity) {
            case CRITICAL -> 0;
            case WARNING -> 1;
            case INFO -> 2;
            case GOOD -> 3;
        };
    }

    private static boolean between(LocalDate date, LocalDate from, LocalDate to) {
        return date != null && !date.isBefore(from) && !date.isAfter(to);
    }

    private static <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> value) {
        return rows.stream().map(value).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
