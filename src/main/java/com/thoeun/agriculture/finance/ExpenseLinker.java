package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.models.Expenses;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.repository.ExpensesRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Keeps an Expense in step with a record that costs money (a paid payroll, a maintenance job),
 * so finance totals include it. The record stores the expense's ID.
 */
@Service
@RequiredArgsConstructor
public class ExpenseLinker {

    private final ExpensesRepository expenses;

    /** Creates, updates or (when amount is empty) deletes the linked expense. Returns its ID. */
    public Long sync(Long expenseId, Farm farm, BigDecimal amount, LocalDate date, String type, String description) {
        Expenses expense = expenseId == null ? null : expenses.findById(expenseId).orElse(null);
        if (amount == null || amount.signum() <= 0) {
            if (expense != null) {
                expenses.delete(expense);
            }
            return null;
        }
        if (expense == null) {
            expense = new Expenses();
        }
        expense.setFarm(farm);
        expense.setExpenseType(type);
        expense.setAmount(amount);
        // Expenses can't be dated in the future
        LocalDate today = LocalDate.now();
        expense.setExpenseDate(date == null || date.isAfter(today) ? today : date);
        expense.setDescription(description.length() > 200 ? description.substring(0, 200) : description);
        return expenses.save(expense).getExpenseId();
    }

    public void remove(Long expenseId) {
        if (expenseId != null) {
            expenses.findById(expenseId).ifPresent(expenses::delete);
        }
    }
}
