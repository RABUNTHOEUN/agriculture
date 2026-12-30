package com.thoeun.agriculture.dto.auth;

public record TwoFactorStatusResponse(boolean enabled, long recoveryCodesRemaining) {
}
