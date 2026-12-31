package com.thoeun.agriculture.services.FieldService;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Field;
import com.thoeun.agriculture.repository.FieldRepository;
import com.thoeun.agriculture.services.FarmService.IFarmService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@AllArgsConstructor
public class FieldService implements IFieldService {


    private final FieldRepository fieldRepository;
    private final IFarmService farmService;
    private final ObjectMapper objectMapper;

    @Override
    public Field createField(Field field) {
        // Ignore any client-supplied ID so create can't overwrite an existing row
        field.setFieldId(null);
        Farm farm = farmService.getFarmById(field.getFarm().getFarmId());
        if (farm == null) {
            throw new ResourceNotFoundException("Farm not Fount!");
        }

        if (fieldRepository.existsByFarmAndFieldName(farm, field.getFieldName())) {
            throw new AlreadyExistsException("Field with the same name already exists in this farm!");
        }

        field.setFarm(farm);
        checkBoundary(field.getBoundary());
        return fieldRepository.save(field);
    }

    @Override
    public Field getFieldById(Long fieldId) {
        return fieldRepository.findById(fieldId)
                .orElseThrow(() -> new ResourceNotFoundException("Field Not Found with ID: " + fieldId));
    }

    @Override
    public List<Field> getAllFields() {
        return fieldRepository.findAll();
    }

    @Override
    public Field updateField(Long Id, Field field) {
        return Optional.ofNullable(getFieldById(Id)).map(oldField -> {
            oldField.setFieldName(field.getFieldName());
            oldField.setSize(field.getSize());
            oldField.setCropType(field.getCropType());
            // Only the map sends a boundary (an empty one clears it); the edit form leaves it alone
            if (field.getBoundary() != null) {
                checkBoundary(field.getBoundary());
                boolean cleared = field.getBoundary().isBlank();
                oldField.setBoundary(cleared ? null : field.getBoundary());
                oldField.setLatitude(cleared ? null : field.getLatitude());
                oldField.setLongitude(cleared ? null : field.getLongitude());
            }

            // Moving to another farm: load it so a missing ID is a 404, not a broken reference
            if (field.getFarmId() != null && !field.getFarmId().equals(oldField.getFarmId())) {
                oldField.setFarm(farmService.getFarmById(field.getFarmId()));
            }

            return fieldRepository.save(oldField);
        }).orElseThrow(() -> new ResourceNotFoundException("Field Not Found with ID: "));
    }

    /** A boundary is a JSON list of at least 3 [latitude, longitude] points. */
    private void checkBoundary(String boundary) {
        if (boundary == null || boundary.isBlank()) {
            return;
        }
        try {
            JsonNode points = objectMapper.readTree(boundary);
            boolean valid = points.isArray() && points.size() >= 3;
            for (JsonNode p : points) {
                valid &= p.isArray() && p.size() == 2 && p.get(0).isNumber() && p.get(1).isNumber()
                        && Math.abs(p.get(0).asDouble()) <= 90 && Math.abs(p.get(1).asDouble()) <= 180;
            }
            if (!valid) {
                throw new BadRequestException("The boundary needs at least 3 points");
            }
        } catch (JsonProcessingException e) {
            throw new BadRequestException("The boundary isn't valid");
        }
    }

    @Override
    public void deleteField(Long fieldId) {
        fieldRepository.findById(fieldId).ifPresentOrElse(fieldRepository::delete, () -> {
            throw new ResourceNotFoundException("Field Not Found!");
        });
    }
}
