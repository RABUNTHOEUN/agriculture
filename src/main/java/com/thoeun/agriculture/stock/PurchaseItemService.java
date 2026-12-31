package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Set;

/** Purchase lines: keep the purchase total, and the stock when the purchase is already received. */
@Service
public class PurchaseItemService extends CrudService<PurchaseItem> {

    private final PurchaseItemRepository items;
    private final PurchaseRepository purchases;
    private final StockService stock;

    public PurchaseItemService(PurchaseItemRepository repository, PurchaseRepository purchases, StockService stock) {
        super(repository, PurchaseItem.class, "Purchase item");
        this.items = repository;
        this.purchases = purchases;
        this.stock = stock;
    }

    @Override
    protected void validate(PurchaseItem incoming, PurchaseItem existing) {
        incoming.setLineTotal(incoming.getQuantity().multiply(incoming.getUnitPrice()));
    }

    @Override
    protected void afterCreate(PurchaseItem saved) {
        if (received(saved)) {
            move(saved, saved.getQuantity());
        }
        recalculate(saved.getPurchase());
    }

    @Override
    protected void afterUpdate(PurchaseItem saved, PurchaseItem previous) {
        if (received(previous)) {
            move(previous, previous.getQuantity().negate());
        }
        if (received(saved)) {
            move(saved, saved.getQuantity());
        }
        recalculate(saved.getPurchase());
        if (!Objects.equals(previous.getPurchaseId(), saved.getPurchaseId())) {
            recalculate(previous.getPurchase());
        }
    }

    @Override
    protected void afterDelete(PurchaseItem item) {
        if (received(item)) {
            move(item, item.getQuantity().negate());
        }
        recalculate(item.getPurchase());
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of();
    }

    private static boolean received(PurchaseItem item) {
        return item.getPurchase().getStatus() == Purchase.Status.RECEIVED;
    }

    private void move(PurchaseItem item, BigDecimal delta) {
        Purchase purchase = item.getPurchase();
        stock.record(item.getInventory(), delta, StockMovement.Source.PURCHASE, purchase.getPurchaseId(), purchase.getPurchaseDate(),
                (delta.signum() > 0 ? "Received: purchase #" : "Reversed: purchase #") + purchase.getPurchaseId());
    }

    private void recalculate(Purchase purchase) {
        purchase.setTotalAmount(items.findByPurchase(purchase).stream()
                .map(PurchaseItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        purchases.save(purchase);
    }
}
