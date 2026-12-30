package com.thoeun.agriculture.iot.model;

/** Small enums shared by the IoT entities. */
public final class IotEnums {

    private IotEnums() {
    }

    public enum DeviceKind {
        // Only reports readings
        SENSOR,
        // Can also execute commands (pumps, valves, relays)
        CONTROLLER,
        // Forwards for other devices (e.g. a LoRaWAN gateway)
        GATEWAY
    }

    public enum Operator {
        LT("<"), LTE("≤"), GT(">"), GTE("≥");

        public final String symbol;

        Operator(String symbol) {
            this.symbol = symbol;
        }

        public boolean test(double value, double threshold) {
            return switch (this) {
                case LT -> value < threshold;
                case LTE -> value <= threshold;
                case GT -> value > threshold;
                case GTE -> value >= threshold;
            };
        }
    }

    public enum Severity {
        INFO, WARNING, CRITICAL
    }

    public enum AlertStatus {
        OPEN, ACKNOWLEDGED, RESOLVED
    }

    public enum CommandStatus {
        // Waiting for the device to fetch it
        PENDING,
        // Delivered to the device, waiting for its result
        SENT,
        SUCCEEDED,
        FAILED,
        // Not fetched before expiresAt
        EXPIRED,
        // Cancelled by a user while still pending
        CANCELLED;

        public boolean isOpen() {
            return this == PENDING || this == SENT;
        }
    }

    public enum CommandSource {
        MANUAL, AUTOMATION
    }
}
