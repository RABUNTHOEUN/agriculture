package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.models.Inventory;
import com.thoeun.agriculture.repository.InventoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The only place stock changes: updates the item and records the movement. */
@Service
@RequiredArgsConstructor
public class StockService {

    private final InventoryRepository inventory;
    private final StockMovementRepository movements;

    /** Records a movement made by a purchase, sale or opening balance. Positive delta = in. */
    @Transactional
    public void record(Inventory item, BigDecimal delta, StockMovement.Source source, Long sourceId, LocalDate date, String reason) {
        if (delta.signum() == 0) {
            return;
        }
        StockMovement movement = new StockMovement();
        movement.setInventory(item);
        movement.setMovementType(delta.signum() > 0 ? StockMovement.MovementType.IN : StockMovement.MovementType.OUT);
        movement.setQuantity(delta.abs());
        movement.setMovementDate(date != null ? date : LocalDate.now());
        movement.setSource(source);
        movement.setSourceId(sourceId);
        movement.setReason(reason);
        movement.setBalanceAfter(apply(item, delta));
        movements.save(movement);
    }

    /** The first movement of a new item: its opening stock, already set on the item. */
    @Transactional
    public void recordOpening(Inventory item) {
        if (item.getQuantity() == null || item.getQuantity().signum() == 0) {
            return;
        }
        StockMovement movement = new StockMovement();
        movement.setInventory(item);
        movement.setMovementType(StockMovement.MovementType.IN);
        movement.setQuantity(item.getQuantity());
        movement.setMovementDate(item.getAvailableFrom() != null ? item.getAvailableFrom() : LocalDate.now());
        movement.setSource(StockMovement.Source.OPENING);
        movement.setReason("Opening stock");
        movement.setBalanceAfter(item.getQuantity());
        movements.save(movement);
    }

    /** Changes the item's stock; refuses to go below zero. Returns the new balance. */
    @Transactional
    public BigDecimal apply(Inventory item, BigDecimal delta) {
        BigDecimal balance = item.getQuantity().add(delta);
        if (balance.signum() < 0) {
            throw new BadRequestException("Not enough stock of " + item.getProductName() + ": " + item.getQuantity().stripTrailingZeros().toPlainString()
                    + (item.getUnit() != null ? " " + item.getUnit() : "") + " available");
        }
        item.setQuantity(balance);
        inventory.save(item);
        return balance;
    }
}
