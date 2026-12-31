package com.thoeun.agriculture.iot.repository;

import com.thoeun.agriculture.iot.model.Alert;
import com.thoeun.agriculture.iot.model.AlertRule;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.model.IotEnums;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AlertRepository extends JpaRepository<Alert, Long> {
    List<Alert> findByStatusInOrderByCreatedAtDesc(Collection<IotEnums.AlertStatus> statuses);

    List<Alert> findByDeviceOrderByCreatedAtDesc(IotDevice device);

    Optional<Alert> findFirstByRuleAndDeviceAndStatusIn(AlertRule rule, IotDevice device, Collection<IotEnums.AlertStatus> statuses);

    long countByStatus(IotEnums.AlertStatus status);

    // "Device offline" alerts are the ones without a rule
    List<Alert> findByRuleIsNullAndStatusIn(Collection<IotEnums.AlertStatus> statuses);

    List<Alert> findByDeviceAndRuleIsNullAndStatusIn(IotDevice device, Collection<IotEnums.AlertStatus> statuses);

    @Modifying
    @Query("delete from Alert a where a.device = :device")
    void deleteByDevice(@Param("device") IotDevice device);

    @Modifying
    @Query("delete from Alert a where a.rule = :rule")
    void deleteByRule(@Param("rule") AlertRule rule);
}
