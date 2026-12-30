package com.thoeun.agriculture.security;

import com.thoeun.agriculture.services.auth.TotpService;
import com.thoeun.agriculture.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class TotpServiceTest {

    // RFC 6238 appendix B test key: ASCII "12345678901234567890"
    private static final String RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    private final MutableClock clock = new MutableClock();
    private final TotpService totp = new TotpService(clock);

    @Test
    void matchesRfc6238TestVectors() {
        // RFC vectors are 8 digits; a 6-digit code is the last six
        assertThat(totp.codeAt(RFC_SECRET, 59 / 30)).isEqualTo("287082");
        assertThat(totp.codeAt(RFC_SECRET, 1111111109L / 30)).isEqualTo("081804");
        assertThat(totp.codeAt(RFC_SECRET, 1234567890L / 30)).isEqualTo("005924");
    }

    @Test
    void acceptsAdjacentStepsButNotReplays() {
        String secret = totp.generateSecret();
        long now = totp.currentStep();

        assertThat(totp.verify(secret, totp.codeAt(secret, now), 0)).isEqualTo(now);
        // Same code again: rejected
        assertThat(totp.verify(secret, totp.codeAt(secret, now), now)).isEqualTo(-1);
        // Next step is within the drift window
        assertThat(totp.verify(secret, totp.codeAt(secret, now + 1), now)).isEqualTo(now + 1);
        // Two steps away is not
        assertThat(totp.verify(secret, totp.codeAt(secret, now + 2), 0)).isEqualTo(-1);

        clock.advance(Duration.ofSeconds(60));
        assertThat(totp.verify(secret, totp.codeAt(secret, now + 2), now + 1)).isEqualTo(now + 2);
    }

    @Test
    void rejectsMalformedCodes() {
        String secret = totp.generateSecret();
        assertThat(totp.verify(secret, null, 0)).isEqualTo(-1);
        assertThat(totp.verify(secret, "12345", 0)).isEqualTo(-1);
        assertThat(totp.verify(secret, "abcdef", 0)).isEqualTo(-1);
    }

    @Test
    void otpauthUriHasWhatAppsNeed() {
        String uri = totp.otpauthUri("alice", "ABC");
        assertThat(uri).startsWith("otpauth://totp/AGC%20Farm%3Aalice?secret=ABC&issuer=AGC%20Farm");
        assertThat(uri).contains("digits=6").contains("period=30");
    }
}
