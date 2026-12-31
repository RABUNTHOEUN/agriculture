package com.thoeun.agriculture.livestockcare;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.models.Livestock;
import com.thoeun.agriculture.repository.LivestockRepository;
import org.springframework.stereotype.Service;

import java.util.Objects;

/** Keeps the animal's "last vaccination" date at its latest vaccination. */
@Service
public class VaccinationService extends CrudService<Vaccination> {

    private final VaccinationRepository vaccinations;
    private final LivestockRepository livestock;

    public VaccinationService(VaccinationRepository repository, LivestockRepository livestock) {
        super(repository, Vaccination.class, "Vaccination");
        this.vaccinations = repository;
        this.livestock = livestock;
    }

    @Override
    protected void afterCreate(Vaccination saved) {
        refresh(saved.getLivestock());
    }

    @Override
    protected void afterUpdate(Vaccination saved, Vaccination previous) {
        refresh(saved.getLivestock());
        if (!Objects.equals(previous.getLivestockId(), saved.getLivestockId())) {
            refresh(previous.getLivestock());
        }
    }

    @Override
    protected void afterDelete(Vaccination entity) {
        refresh(entity.getLivestock());
    }

    private void refresh(Livestock animal) {
        vaccinations.findFirstByLivestockOrderByVaccinationDateDesc(animal)
                .ifPresent(latest -> animal.setVaccinationDate(latest.getVaccinationDate()));
        livestock.save(animal);
    }
}
