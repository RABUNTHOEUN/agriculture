package com.thoeun.agriculture.livestockcare;

import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Inventory;
import com.thoeun.agriculture.models.Livestock;

import java.util.Objects;

/** Shared checks for records that belong to a farm and may point at its animals and stock. */
final class StockLinkedRecords {

    private StockLinkedRecords() {
    }

    static void sameFarm(Farm farm, Livestock animal, Inventory item) {
        if (animal != null && !Objects.equals(animal.getFarmId(), farm.getFarmId())) {
            throw new BadRequestException("That animal is on a different farm");
        }
        if (item != null && !Objects.equals(item.getFarmId(), farm.getFarmId())) {
            throw new BadRequestException("That stock item belongs to a different farm");
        }
    }
}
