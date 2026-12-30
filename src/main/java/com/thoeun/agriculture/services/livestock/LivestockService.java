package com.thoeun.agriculture.services.livestock;

import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Livestock;
import com.thoeun.agriculture.repository.LivestockRepository;
import com.thoeun.agriculture.services.FarmService.IFarmService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@AllArgsConstructor
public class LivestockService implements ILivestockService {

    private final LivestockRepository livestockRepository;
    private final IFarmService farmService;

    @Override
    public Livestock createLivestock(Livestock livestock) {
        // Ignore any client-supplied ID so create can't overwrite an existing row
        livestock.setLivestockId(null);
        Farm farm = farmService.getFarmById(livestock.getFarm().getFarmId());
        if (farm == null) {
            throw  new ResourceNotFoundException("Farm Not Found!");
        }
        livestock.setFarm(farm);
        return livestockRepository.save(livestock);
    }

    @Override
    public Livestock getLivestockById(Long livestockId) {
        return livestockRepository.findById(livestockId)
                .orElseThrow(() -> new ResourceNotFoundException("Livestock not found with ID: " + livestockId));
    }

    @Override
    public List<Livestock> getAllLivestock() {
        try {
            return livestockRepository.findAll();
        } catch (ResourceNotFoundException e) {
            throw new ResourceNotFoundException("Error : ");
        }
    }

    @Override
    public Livestock updateLivestock(Long livestockId, Livestock livestock) {
        Livestock updateLivestock = livestockRepository.findById(livestockId).orElseThrow(() -> new ResourceNotFoundException("Livestock not found!"));
        updateLivestock.setAnimalType(livestock.getAnimalType());
        updateLivestock.setBreed(livestock.getBreed());
        updateLivestock.setDateOfBirth(livestock.getDateOfBirth());
        updateLivestock.setHealthStatus(livestock.getHealthStatus());
        updateLivestock.setVaccinationDate(livestock.getVaccinationDate());
        // Moving to another farm: load it so a missing ID is a 404, not a broken reference
        if (livestock.getFarmId() != null && !livestock.getFarmId().equals(updateLivestock.getFarmId())) {
            updateLivestock.setFarm(farmService.getFarmById(livestock.getFarmId()));
        }
        return livestockRepository.save(updateLivestock);
    }

    @Override
    public void deleteLivestock(Long livestockId) {
        livestockRepository.findById(livestockId).ifPresentOrElse(livestockRepository::delete, () -> {
            throw new ResourceNotFoundException("Livestock Not Found!");
        });
    }
}
