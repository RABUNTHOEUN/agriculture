package com.thoeun.agriculture.crud;

import com.thoeun.agriculture.models.Farm;

/**
 * Runs before a farm and its records are deleted. Hibernate cascades a farm's collections in
 * alphabetical order, so records that point at each other across collections (a purchase line
 * at a stock item) are cleaned up here first, in the right order.
 */
public interface BeforeFarmDelete {

    void beforeFarmDelete(Farm farm);
}
