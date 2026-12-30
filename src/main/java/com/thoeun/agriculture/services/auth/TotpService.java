package com.thoeun.agriculture.services.auth;

import org.apache.commons.codec.binary.Base32;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;

/**
 * RFC 6238 time-based one-time passwords, compatible with Google Authenticator,
 * Microsoft Authenticator, Authy, 1Password and similar apps: HMAC-SHA1, 6 digits,
 * 30-second steps.
 */
@Service
public class TotpService {

    public static final String ISSUER = "AGC Farm";
    private static final int DIGITS = 6;
    private static final int PERIOD_SECONDS = 30;
    // Accept the previous and next step too, to tolerate clock drift
    private static final int WINDOW = 1;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Clock clock;

    public TotpService(Clock clock) {
        this.clock = clock;
    }

    /** 160-bit random secret, base32 without padding (what authenticator apps expect). */
    public String generateSecret() {
        byte[] bytes = new byte[20];
        RANDOM.nextBytes(bytes);
        return new Base32().encodeToString(bytes).replace("=", "");
    }

    public String otpauthUri(String accountName, String secret) {
        String label = encode(ISSUER + ":" + accountName);
        return "otpauth://totp/" + label + "?secret=" + secret + "&issuer=" + encode(ISSUER)
                + "&algorithm=SHA1&digits=" + DIGITS + "&period=" + PERIOD_SECONDS;
    }

    public long currentStep() {
        return clock.millis() / 1000 / PERIOD_SECONDS;
    }

    /**
     * Returns the matched time step, or -1. A step at or before {@code lastUsedStep}
     * never matches, so each code works only once.
     */
    public long verify(String secret, String code, long lastUsedStep) {
        if (code == null || !code.matches("\\d{" + DIGITS + "}")) {
            return -1;
        }
        byte[] key = new Base32().decode(secret);
        long now = currentStep();
        byte[] given = code.getBytes(StandardCharsets.US_ASCII);
        for (long step = now - WINDOW; step <= now + WINDOW; step++) {
            byte[] expected = codeAt(key, step).getBytes(StandardCharsets.US_ASCII);
            if (step > lastUsedStep && MessageDigest.isEqual(expected, given)) {
                return step;
            }
        }
        return -1;
    }

    /** The code for a given step. Public for tests. */
    public String codeAt(String secret, long step) {
        return codeAt(new Base32().decode(secret), step);
    }

    private static String codeAt(byte[] key, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24) | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8) | (hash[offset + 3] & 0xff);
            int otp = binary % (int) Math.pow(10, DIGITS);
            return String.format("%0" + DIGITS + "d", otp);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 not available", e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
