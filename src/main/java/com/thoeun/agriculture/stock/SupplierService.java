package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

@Service
public class SupplierService extends CrudService<Supplier> {

    private final SupplierRepository suppliers;
    private final PurchaseRepository purchases;

    public SupplierService(SupplierRepository repository, PurchaseRepository purchases) {
        super(repository, Supplier.class, "Supplier");
        this.suppliers = repository;
        this.purchases = purchases;
    }

    @Override
    protected void validate(Supplier incoming, Supplier existing) {
        boolean renamed = existing == null || !existing.getName().equalsIgnoreCase(incoming.getName());
        if (renamed && suppliers.existsByNameIgnoreCase(incoming.getName())) {
            throw new AlreadyExistsException("A supplier named " + incoming.getName() + " already exists");
        }
        if (incoming.getCategory() == null) {
            incoming.setCategory(existing != null ? existing.getCategory() : ItemCategory.OTHER);
        }
    }

    @Override
    protected void beforeDelete(Supplier supplier) {
        if (purchases.existsBySupplier(supplier)) {
            throw new BadRequestException("This supplier has purchases, so it can't be deleted");
        }
    }
}
