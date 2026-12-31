package com.thoeun.agriculture.livestockcare;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.stock.StockMovement;
import com.thoeun.agriculture.stock.StockService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/** Produce recorded against a stock item is added to it. */
@Service
public class ProductionRecordService extends CrudService<ProductionRecord> {

    private final StockService stock;

    public ProductionRecordService(ProductionRecordRepository repository, StockService stock) {
        super(repository, ProductionRecord.class, "Production record");
        this.stock = stock;
    }

    @Override
    protected void validate(ProductionRecord incoming, ProductionRecord existing) {
        StockLinkedRecords.sameFarm(incoming.getFarm(), incoming.getLivestock(), incoming.getInventory());
        if (incoming.getUnit() == null && incoming.getInventory() != null) {
            incoming.setUnit(incoming.getInventory().getUnit());
        }
    }

    @Override
    protected void afterCreate(ProductionRecord saved) {
        move(saved, 1);
    }

    @Override
    protected void afterUpdate(ProductionRecord saved, ProductionRecord previous) {
        move(previous, -1);
        move(saved, 1);
    }

    @Override
    protected void beforeDelete(ProductionRecord record) {
        move(record, -1);
    }

    private void move(ProductionRecord record, int sign) {
        if (record.getInventory() == null) {
            return;
        }
        BigDecimal delta = sign > 0 ? record.getQuantity() : record.getQuantity().negate();
        stock.record(record.getInventory(), delta, StockMovement.Source.PRODUCTION, record.getProductionRecordId(), record.getRecordDate(),
                (sign > 0 ? "Produced: " : "Production changed: ") + record.getProductType());
    }
}
