package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

@Service
public class BudgetService extends CrudService<Budget> {

    public BudgetService(BudgetRepository repository) {
        super(repository, Budget.class, "Budget");
    }

    @Override
    protected void validate(Budget incoming, Budget existing) {
        if (incoming.getPeriodEnd().isBefore(incoming.getPeriodStart())) {
            throw new BadRequestException("The period can't end before it starts");
        }
    }
}
