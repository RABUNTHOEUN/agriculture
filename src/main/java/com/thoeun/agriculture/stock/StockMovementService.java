package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

import java.util.Set;

/** Manual stock changes (counts, losses, farm use). Automatic ones belong to their purchase or sale. */
@Service
public class StockMovementService extends CrudService<StockMovement> {

    private final StockMovementRepository movements;
    private final StockService stock;

    public StockMovementService(StockMovementRepository repository, StockService stock) {
        super(repository, StockMovement.class, "Stock movement");
        this.movements = repository;
        this.stock = stock;
    }

    @Override
    protected void validate(StockMovement incoming, StockMovement existing) {
        if (existing != null && existing.getSource() != StockMovement.Source.MANUAL) {
            throw new BadRequestException(automaticMessage(existing));
        }
        incoming.setSource(StockMovement.Source.MANUAL);
        incoming.setSourceId(null);
    }

    @Override
    protected void afterCreate(StockMovement saved) {
        saved.setBalanceAfter(stock.apply(saved.getInventory(), saved.delta()));
        movements.save(saved);
    }

    @Override
    protected void afterUpdate(StockMovement saved, StockMovement previous) {
        stock.apply(previous.getInventory(), previous.delta().negate());
        saved.setBalanceAfter(stock.apply(saved.getInventory(), saved.delta()));
        movements.save(saved);
    }

    @Override
    protected void beforeDelete(StockMovement movement) {
        if (movement.getSource() != StockMovement.Source.MANUAL) {
            throw new BadRequestException(automaticMessage(movement));
        }
        stock.apply(movement.getInventory(), movement.delta().negate());
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of("source", "sourceId", "balanceAfter");
    }

    private static String automaticMessage(StockMovement movement) {
        return switch (movement.getSource()) {
            case PURCHASE -> "This movement comes from a purchase; change the purchase instead";
            case SALE -> "This movement comes from a sale; change the sale instead";
            case FEED -> "This movement comes from a feed record; change that instead";
            case PRODUCTION -> "This movement comes from a production record; change that instead";
            case ORDER -> "This movement comes from a customer order; change the order instead";
            default -> "The opening stock can't be changed; record a new movement instead";
        };
    }
}
