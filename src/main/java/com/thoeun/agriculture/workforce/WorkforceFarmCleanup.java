package com.thoeun.agriculture.workforce;

import com.thoeun.agriculture.crud.BeforeFarmDelete;
import com.thoeun.agriculture.models.Farm;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/** Tasks point at the farm's employees and fields: remove them before those go. */
@Component
class WorkforceFarmCleanup implements BeforeFarmDelete {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void beforeFarmDelete(Farm farm) {
        farm.getWorkAssignments().forEach(entityManager::remove);
        farm.getWorkAssignments().clear();
        entityManager.flush();
    }
}
