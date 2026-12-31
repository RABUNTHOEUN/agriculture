package com.thoeun.agriculture.livestockcare;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Breeding: the due date follows the species' gestation unless given; a birth needs a date after breeding. */
@Service
public class BreedingRecordService extends CrudService<BreedingRecord> {

    /** Average gestation in days, matched against the animal type. */
    private static final Map<String, Integer> GESTATION_DAYS = Map.of(
            "cow", 283, "cattle", 283, "buffalo", 310, "goat", 150, "sheep", 147,
            "pig", 114, "swine", 114, "horse", 340, "rabbit", 31);

    public BreedingRecordService(BreedingRecordRepository repository) {
        super(repository, BreedingRecord.class, "Breeding record");
    }

    @Override
    protected void validate(BreedingRecord incoming, BreedingRecord existing) {
        if (incoming.getSire() != null && Objects.equals(incoming.getSireId(), incoming.getLivestockId())) {
            throw new BadRequestException("An animal can't be its own sire");
        }
        if (incoming.getMethod() == null) {
            incoming.setMethod(BreedingRecord.Method.NATURAL);
        }
        if (incoming.getStatus() == null) {
            incoming.setStatus(BreedingRecord.BreedingStatus.BRED);
        }
        if (incoming.getExpectedDueDate() == null) {
            incoming.setExpectedDueDate(dueDate(incoming.getLivestock().getAnimalType(), incoming.getBreedingDate()));
        }
        if (incoming.getStatus() == BreedingRecord.BreedingStatus.BIRTHED && incoming.getBirthDate() == null) {
            incoming.setBirthDate(LocalDate.now());
        }
        if (incoming.getBirthDate() != null && incoming.getBirthDate().isBefore(incoming.getBreedingDate())) {
            throw new BadRequestException("The birth can't be before the breeding date");
        }
    }

    static LocalDate dueDate(String animalType, LocalDate bred) {
        if (animalType == null) {
            return null;
        }
        String type = animalType.toLowerCase(Locale.ROOT);
        return GESTATION_DAYS.entrySet().stream()
                .filter(e -> type.contains(e.getKey()))
                .findFirst()
                .map(e -> bred.plusDays(e.getValue()))
                .orElse(null);
    }
}
