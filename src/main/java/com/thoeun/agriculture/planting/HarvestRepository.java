package com.thoeun.agriculture.planting;

import com.thoeun.agriculture.models.Crop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HarvestRepository extends JpaRepository<Harvest, Long> {

    List<Harvest> findByCrop(Crop crop);
}
