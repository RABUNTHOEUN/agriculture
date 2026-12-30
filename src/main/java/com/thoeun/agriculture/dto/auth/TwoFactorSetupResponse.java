package com.thoeun.agriculture.dto.auth;

/** Shown once during setup: the QR code encodes otpauthUri; secret is for manual entry. */
public record TwoFactorSetupResponse(String secret, String otpauthUri) {
}
