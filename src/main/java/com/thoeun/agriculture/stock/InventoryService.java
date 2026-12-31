package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.models.Inventory;
import com.thoeun.agriculture.repository.InventoryRepository;
import com.thoeun.agriculture.repository.SalesRepository;
import org.springframework.stereotype.Service;

import java.util.Set;

/** Stock items. The quantity is the opening stock on create; after that, stock movements change it. */
@Service
public class InventoryService extends CrudService<Inventory> {

    private final InventoryRepository items;
    private final PurchaseItemRepository purchaseItems;
    private final SalesRepository sales;
    private final StockService stock;

    public InventoryService(InventoryRepository repository, PurchaseItemRepository purchaseItems, SalesRepository sales, StockService stock) {
        super(repository, Inventory.class, "Inventory item");
        this.items = repository;
        this.purchaseItems = purchaseItems;
        this.sales = sales;
        this.stock = stock;
    }

    @Override
    protected void validate(Inventory incoming, Inventory existing) {
        boolean renamed = existing == null || !existing.getProductName().equalsIgnoreCase(incoming.getProductName());
        if (renamed && items.existsByProductName(incoming.getProductName())) {
            throw new AlreadyExistsException("An item named " + incoming.getProductName() + " already exists");
        }
        if (incoming.getCategory() == null) {
            incoming.setCategory(existing != null ? existing.getCategory() : ItemCategory.OTHER);
        }
    }

    @Override
    protected void afterCreate(Inventory saved) {
        stock.recordOpening(saved);
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of("createdAt", "quantity");
    }

    @Override
    protected void beforeDelete(Inventory item) {
        if (purchaseItems.existsByInventory(item) || sales.existsByInventory(item)) {
            throw new BadRequestException("This item is used by purchases or sales, so it can't be deleted");
        }
    }
}
