package com.thoeun.agriculture.iot.repository;

import com.thoeun.agriculture.iot.model.IotDevice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IotDeviceRepository extends JpaRepository<IotDevice, Long> {
    // Runs as root (before the device's organization is known), so it searches all organizations
    Optional<IotDevice> findByApiKeyHash(String apiKeyHash);

    List<IotDevice> findAllByOrderByNameAsc();

    List<IotDevice> findByFieldFieldId(Long fieldId);
}
