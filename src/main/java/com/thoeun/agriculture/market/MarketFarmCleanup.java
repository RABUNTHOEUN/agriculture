package com.thoeun.agriculture.market;

import com.thoeun.agriculture.crud.BeforeFarmDelete;
import com.thoeun.agriculture.models.Farm;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/** Order lines point at the farm's products: remove the orders before the products go. */
@Component
class MarketFarmCleanup implements BeforeFarmDelete {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void beforeFarmDelete(Farm farm) {
        farm.getSalesOrders().forEach(entityManager::remove);
        farm.getSalesOrders().clear();
        entityManager.flush();
    }
}
