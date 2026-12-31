package com.thoeun.agriculture.equipment;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.finance.ExpenseLinker;
import org.springframework.stereotype.Service;

import java.util.Set;

/** Maintenance updates the machine's hour meter and next service date, and books its cost as an expense. */
@Service
public class MaintenanceService extends CrudService<Maintenance> {

    private final MaintenanceRepository records;
    private final EquipmentRepository equipment;
    private final ExpenseLinker expenses;

    public MaintenanceService(MaintenanceRepository repository, EquipmentRepository equipment, ExpenseLinker expenses) {
        super(repository, Maintenance.class, "Maintenance record");
        this.records = repository;
        this.equipment = equipment;
        this.expenses = expenses;
    }

    @Override
    protected void validate(Maintenance incoming, Maintenance existing) {
        if (incoming.getMaintenanceType() == null) {
            incoming.setMaintenanceType(Maintenance.MaintenanceType.SERVICE);
        }
    }

    @Override
    protected void afterCreate(Maintenance saved) {
        updateEquipment(saved);
        syncExpense(saved);
    }

    @Override
    protected void afterUpdate(Maintenance saved, Maintenance previous) {
        updateEquipment(saved);
        syncExpense(saved);
    }

    @Override
    protected void beforeDelete(Maintenance record) {
        expenses.remove(record.getExpenseId());
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of("expenseId");
    }

    private void updateEquipment(Maintenance record) {
        Equipment machine = record.getEquipment();
        if (record.getMeterReading() != null && (machine.getHoursUsed() == null || record.getMeterReading().compareTo(machine.getHoursUsed()) > 0)) {
            machine.setHoursUsed(record.getMeterReading());
        }
        if (record.getNextDueDate() != null) {
            machine.setNextServiceDate(record.getNextDueDate());
        }
        equipment.save(machine);
    }

    private void syncExpense(Maintenance record) {
        Equipment machine = record.getEquipment();
        Long id = expenses.sync(record.getExpenseId(), machine.getFarm(), record.getCost(), record.getMaintenanceDate(), "Maintenance",
                "Maintenance: " + machine.getName() + (record.getDescription() != null ? " (" + record.getDescription() + ")" : ""));
        record.setExpenseId(id);
        records.save(record);
    }
}
