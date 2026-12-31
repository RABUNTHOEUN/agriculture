package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudService;
import org.springframework.stereotype.Service;

import java.util.Set;

/** Marking a purchase received puts its items into stock; un-receiving or deleting takes them out. */
@Service
public class PurchaseService extends CrudService<Purchase> {

    private final PurchaseItemRepository items;
    private final StockService stock;

    public PurchaseService(PurchaseRepository repository, PurchaseItemRepository items, StockService stock) {
        super(repository, Purchase.class, "Purchase");
        this.items = items;
        this.stock = stock;
    }

    @Override
    protected void validate(Purchase incoming, Purchase existing) {
        if (incoming.getStatus() == null) {
            incoming.setStatus(existing != null ? existing.getStatus() : Purchase.Status.ORDERED);
        }
    }

    @Override
    protected void afterUpdate(Purchase saved, Purchase previous) {
        boolean was = previous.getStatus() == Purchase.Status.RECEIVED;
        boolean is = saved.getStatus() == Purchase.Status.RECEIVED;
        if (!was && is) {
            moveStock(saved, 1);
        } else if (was && !is) {
            moveStock(saved, -1);
        }
    }

    @Override
    protected void beforeDelete(Purchase purchase) {
        if (purchase.getStatus() == Purchase.Status.RECEIVED) {
            moveStock(purchase, -1);
        }
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of("totalAmount");
    }

    private void moveStock(Purchase purchase, int sign) {
        for (PurchaseItem item : items.findByPurchase(purchase)) {
            stock.record(item.getInventory(), sign > 0 ? item.getQuantity() : item.getQuantity().negate(), StockMovement.Source.PURCHASE,
                    purchase.getPurchaseId(), purchase.getPurchaseDate(), (sign > 0 ? "Received: purchase #" : "Reversed: purchase #") + purchase.getPurchaseId());
        }
    }
}
