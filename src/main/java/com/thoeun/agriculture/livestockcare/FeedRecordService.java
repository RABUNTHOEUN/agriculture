package com.thoeun.agriculture.livestockcare;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.stock.StockMovement;
import com.thoeun.agriculture.stock.StockService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/** Feed taken from a stock item is deducted from it; the cost defaults to the item's price. */
@Service
public class FeedRecordService extends CrudService<FeedRecord> {

    private final StockService stock;

    public FeedRecordService(FeedRecordRepository repository, StockService stock) {
        super(repository, FeedRecord.class, "Feed record");
        this.stock = stock;
    }

    @Override
    protected void validate(FeedRecord incoming, FeedRecord existing) {
        StockLinkedRecords.sameFarm(incoming.getFarm(), incoming.getLivestock(), incoming.getInventory());
        if (incoming.getCost() == null && incoming.getInventory() != null) {
            incoming.setCost(incoming.getQuantity().multiply(incoming.getInventory().getPricePerUnit()));
        }
        if (incoming.getUnit() == null && incoming.getInventory() != null) {
            incoming.setUnit(incoming.getInventory().getUnit());
        }
    }

    @Override
    protected void afterCreate(FeedRecord saved) {
        move(saved, -1);
    }

    @Override
    protected void afterUpdate(FeedRecord saved, FeedRecord previous) {
        move(previous, 1);
        move(saved, -1);
    }

    @Override
    protected void beforeDelete(FeedRecord record) {
        move(record, 1);
    }

    private void move(FeedRecord record, int sign) {
        if (record.getInventory() == null) {
            return;
        }
        BigDecimal delta = sign < 0 ? record.getQuantity().negate() : record.getQuantity();
        stock.record(record.getInventory(), delta, StockMovement.Source.FEED, record.getFeedRecordId(), record.getFeedDate(),
                (sign < 0 ? "Fed: " : "Feeding changed: ") + record.getFeedType());
    }
}
