package com.thoeun.agriculture.planting;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.models.Crop;
import com.thoeun.agriculture.repository.CropRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Harvests roll up into their crop cycle: the actual yield (tonnes) is the sum of the
 * harvests (kg), the harvest date is the latest one, and a final harvest marks the crop harvested.
 */
@Service
public class HarvestService extends CrudService<Harvest> {

    private static final BigDecimal KG_PER_TONNE = BigDecimal.valueOf(1000);

    private final HarvestRepository harvests;
    private final CropRepository crops;

    public HarvestService(HarvestRepository repository, CropRepository crops) {
        super(repository, Harvest.class, "Harvest");
        this.harvests = repository;
        this.crops = crops;
    }

    @Override
    protected void validate(Harvest incoming, Harvest existing) {
        Crop crop = incoming.getCrop();
        if (crop.getPlantingDate() != null && incoming.getHarvestDate().isBefore(crop.getPlantingDate())) {
            throw new BadRequestException("Harvest date can't be before the planting date");
        }
    }

    @Override
    protected void afterCreate(Harvest saved) {
        rollUp(saved.getCrop());
    }

    @Override
    protected void afterUpdate(Harvest saved, Harvest previous) {
        rollUp(saved.getCrop());
        // Moved to another crop: that one loses the harvest
        if (!Objects.equals(previous.getCropId(), saved.getCropId())) {
            rollUp(previous.getCrop());
        }
    }

    @Override
    protected void afterDelete(Harvest entity) {
        rollUp(entity.getCrop());
    }

    private void rollUp(Crop crop) {
        List<Harvest> all = harvests.findByCrop(crop);
        if (all.isEmpty()) {
            // Nothing recorded any more: an earlier "harvested" came from harvests, so step back
            crop.setActualYield(null);
            if (crop.getStatus() == Crop.CropStatus.HARVESTED) {
                crop.setStatus(Crop.CropStatus.GROWING);
            }
        } else {
            BigDecimal kg = all.stream().map(Harvest::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
            crop.setActualYield(kg.divide(KG_PER_TONNE, 3, RoundingMode.HALF_UP));
            crop.setHarvestDate(all.stream().map(Harvest::getHarvestDate).max(Comparator.naturalOrder()).orElse((LocalDate) null));
            if (all.stream().anyMatch(Harvest::isFinalHarvest)) {
                crop.setStatus(Crop.CropStatus.HARVESTED);
            } else if (crop.getStatus() == Crop.CropStatus.PLANNED || crop.getStatus() == Crop.CropStatus.PLANTED) {
                crop.setStatus(Crop.CropStatus.GROWING);
            }
        }
        crops.save(crop);
    }
}
