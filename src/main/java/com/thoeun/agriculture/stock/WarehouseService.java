package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.repository.InventoryRepository;
import org.springframework.stereotype.Service;

@Service
public class WarehouseService extends CrudService<Warehouse> {

    private final InventoryRepository items;

    public WarehouseService(WarehouseRepository repository, InventoryRepository items) {
        super(repository, Warehouse.class, "Warehouse");
        this.items = items;
    }

    @Override
    protected void beforeDelete(Warehouse warehouse) {
        if (items.existsByWarehouse(warehouse)) {
            throw new BadRequestException("Move or delete the items stored here first");
        }
    }
}
