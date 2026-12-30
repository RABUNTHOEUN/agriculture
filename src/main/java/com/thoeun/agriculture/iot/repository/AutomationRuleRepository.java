package com.thoeun.agriculture.iot.repository;

import com.thoeun.agriculture.iot.model.AutomationRule;
import com.thoeun.agriculture.iot.model.IotDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AutomationRuleRepository extends JpaRepository<AutomationRule, Long> {
    List<AutomationRule> findAllByOrderByNameAsc();

    @Query("select r from AutomationRule r where r.enabled = true and r.metric = :metric and (r.sourceDevice is null or r.sourceDevice = :device)")
    List<AutomationRule> findApplicable(@Param("device") IotDevice device, @Param("metric") String metric);

    @Modifying
    @Query("delete from AutomationRule r where r.sourceDevice = :device or r.targetDevice = :device")
    void deleteByDevice(@Param("device") IotDevice device);
}
