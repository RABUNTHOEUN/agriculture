package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.BeforeFarmDelete;
import com.thoeun.agriculture.models.Farm;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/** Purchases (and their lines) and sales point at the farm's stock items: remove those links first. */
@Component
class StockFarmCleanup implements BeforeFarmDelete {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void beforeFarmDelete(Farm farm) {
        farm.getPurchases().forEach(entityManager::remove);
        farm.getPurchases().clear();
        farm.getSalesList().forEach(sale -> sale.setInventory(null));
        entityManager.flush();
    }
}
