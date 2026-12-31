package com.thoeun.agriculture.iot;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Schema changes {@code ddl-auto=update} can't make. Hibernate adds columns but never relaxes
 * NOT NULL, so databases created before "device offline" alerts (which have no rule) still
 * require {@code iot_alert.alert_rule_id}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IotSchemaFix implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        // On H2, database() isn't the schema name, so this finds nothing; tests create the column nullable anyway
        List<String> nullable = jdbc.queryForList("""
                select is_nullable from information_schema.columns
                where table_schema = database() and lower(table_name) = 'iot_alert' and lower(column_name) = 'alert_rule_id'
                """, String.class);
        if (!nullable.isEmpty() && "NO".equalsIgnoreCase(nullable.get(0))) {
            jdbc.execute("alter table iot_alert modify alert_rule_id bigint null");
            log.info("Made iot_alert.alert_rule_id nullable (for device offline alerts)");
        }
    }
}
