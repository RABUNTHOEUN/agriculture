package com.thoeun.agriculture.dto.auth;

import java.util.List;

/**
 * Password accepted, second factor still needed. {@code mfaToken} is a short-lived
 * ticket for /auth/2fa/verify; it grants no API access by itself.
 */
public record MfaChallengeResponse(boolean mfaRequired, String mfaToken, List<String> methods) implements LoginResult {
}
