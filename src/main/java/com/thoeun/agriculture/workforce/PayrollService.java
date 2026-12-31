package com.thoeun.agriculture.workforce;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.finance.ExpenseLinker;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;

/**
 * Payroll is worked out from attendance in the period: daily pay counts present days (half days
 * as 0.5), hourly pay counts hours plus overtime, monthly pay is the rate. Paid payrolls are
 * recorded as an expense on the employee's farm.
 */
@Service
public class PayrollService extends CrudService<Payroll> {

    private static final BigDecimal HALF = new BigDecimal("0.5");

    private final AttendanceRepository attendance;
    private final ExpenseLinker expenses;
    private final PayrollRepository payrolls;

    public PayrollService(PayrollRepository repository, AttendanceRepository attendance, ExpenseLinker expenses) {
        super(repository, Payroll.class, "Payroll");
        this.payrolls = repository;
        this.attendance = attendance;
        this.expenses = expenses;
    }

    @Override
    protected void validate(Payroll incoming, Payroll existing) {
        if (incoming.getPeriodEnd().isBefore(incoming.getPeriodStart())) {
            throw new BadRequestException("The period can't end before it starts");
        }
        if (incoming.getStatus() == null) {
            incoming.setStatus(Payroll.PayrollStatus.DRAFT);
        }
        Employee employee = incoming.getEmployee();
        List<Attendance> days = attendance.findByEmployeeAndWorkDateBetween(employee, incoming.getPeriodStart(), incoming.getPeriodEnd());
        BigDecimal daysWorked = BigDecimal.ZERO;
        BigDecimal hours = BigDecimal.ZERO;
        for (Attendance day : days) {
            if (day.getStatus() == Attendance.AttendanceStatus.PRESENT) {
                daysWorked = daysWorked.add(BigDecimal.ONE);
            } else if (day.getStatus() == Attendance.AttendanceStatus.HALF_DAY) {
                daysWorked = daysWorked.add(HALF);
            }
            hours = hours.add(orZero(day.getHoursWorked())).add(orZero(day.getOvertimeHours()));
        }
        BigDecimal gross = switch (employee.getPayType()) {
            case DAILY -> daysWorked.multiply(employee.getPayRate());
            case HOURLY -> hours.multiply(employee.getPayRate());
            case MONTHLY -> employee.getPayRate();
        };
        BigDecimal net = gross.add(orZero(incoming.getBonus())).subtract(orZero(incoming.getDeductions()));
        if (net.signum() < 0) {
            throw new BadRequestException("Deductions can't be more than the pay");
        }
        incoming.setDaysWorked(daysWorked);
        incoming.setHoursWorked(hours);
        incoming.setGrossPay(gross.setScale(2, RoundingMode.HALF_UP));
        incoming.setNetPay(net.setScale(2, RoundingMode.HALF_UP));
        if (incoming.getStatus() == Payroll.PayrollStatus.PAID && incoming.getPaidDate() == null) {
            incoming.setPaidDate(java.time.LocalDate.now());
        }
        if (incoming.getStatus() == Payroll.PayrollStatus.DRAFT) {
            incoming.setPaidDate(null);
        }
    }

    @Override
    protected void afterCreate(Payroll saved) {
        syncExpense(saved);
    }

    @Override
    protected void afterUpdate(Payroll saved, Payroll previous) {
        syncExpense(saved);
    }

    @Override
    protected void beforeDelete(Payroll payroll) {
        expenses.remove(payroll.getExpenseId());
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of("expenseId");
    }

    private void syncExpense(Payroll payroll) {
        Employee employee = payroll.getEmployee();
        BigDecimal amount = payroll.getStatus() == Payroll.PayrollStatus.PAID ? payroll.getNetPay() : null;
        Long id = expenses.sync(payroll.getExpenseId(), employee.getFarm(), amount, payroll.getPaidDate(), "Payroll",
                "Payroll: " + employee.getFullName() + " " + payroll.getPeriodStart() + " to " + payroll.getPeriodEnd());
        payroll.setExpenseId(id);
        payrolls.save(payroll);
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
