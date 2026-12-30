package com.thoeun.agriculture.dto.auth;

import com.fasterxml.jackson.databind.JsonNode;

/** WebAuthn options for navigator.credentials.create/get; echo requestId back on verify. */
public record PasskeyOptionsResponse(String requestId, JsonNode publicKey) {
}
