package com.thoeun.agriculture.iot;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/** Bound from {@code app.iot.*}. */
@ConfigurationProperties(prefix = "app.iot")
public record IotProperties(
        // A device counts as online if it reported within this window
        Duration onlineWindow,
        // Commands not fetched by the device within this time expire
        Duration commandTtl,
        // Readings older than this are purged daily
        int retentionDays) {

    @Configuration
    @EnableConfigurationProperties(IotProperties.class)
    static class Config {
    }
}
