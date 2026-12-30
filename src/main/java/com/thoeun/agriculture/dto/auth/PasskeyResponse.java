package com.thoeun.agriculture.dto.auth;

import com.thoeun.agriculture.models.PasskeyCredential;

import java.time.Instant;

public record PasskeyResponse(Long passkeyId, String name, Instant createdAt, Instant lastUsedAt) {
    public static PasskeyResponse from(PasskeyCredential p) {
        return new PasskeyResponse(p.getPasskeyId(), p.getName(), p.getCreatedAt(), p.getLastUsedAt());
    }
}
