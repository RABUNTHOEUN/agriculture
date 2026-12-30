package com.thoeun.agriculture.dto.auth;

/**
 * What /auth/login returns: either real tokens ({@link AuthResponse}) or, when the
 * user has 2FA on, a {@link MfaChallengeResponse} to finish at /auth/2fa/verify.
 */
public sealed interface LoginResult permits AuthResponse, MfaChallengeResponse {
}
