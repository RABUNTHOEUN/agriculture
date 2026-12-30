package com.thoeun.agriculture.iot.repository;

import com.thoeun.agriculture.iot.model.AlertRule;
import com.thoeun.agriculture.iot.model.IotDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AlertRuleRepository extends JpaRepository<AlertRule, Long> {
    List<AlertRule> findAllByOrderByNameAsc();

    // Rules that apply to this device's reading of this metric
    @Query("select r from AlertRule r where r.enabled = true and r.metric = :metric and (r.device is null or r.device = :device)")
    List<AlertRule> findApplicable(@Param("device") IotDevice device, @Param("metric") String metric);

    @Modifying
    @Query("delete from AlertRule r where r.device = :device")
    void deleteByDevice(@Param("device") IotDevice device);
}
