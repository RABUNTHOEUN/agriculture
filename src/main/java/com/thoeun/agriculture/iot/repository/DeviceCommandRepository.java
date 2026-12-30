package com.thoeun.agriculture.iot.repository;

import com.thoeun.agriculture.iot.model.DeviceCommand;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.IotEnums;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface DeviceCommandRepository extends JpaRepository<DeviceCommand, Long> {
    List<DeviceCommand> findByDeviceOrderByCreatedAtDesc(IotDevice device);

    List<DeviceCommand> findAllByOrderByCreatedAtDesc();

    List<DeviceCommand> findByDeviceAndStatusOrderByCreatedAtAsc(IotDevice device, IotEnums.CommandStatus status);

    boolean existsByAutomationRuleIdAndStatusIn(Long automationRuleId, Collection<IotEnums.CommandStatus> statuses);

    @Modifying
    @Query("delete from DeviceCommand c where c.device = :device")
    void deleteByDevice(@Param("device") IotDevice device);
}
