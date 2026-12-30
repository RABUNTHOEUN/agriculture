package com.thoeun.agriculture.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-GCM encryption for secrets that must be stored but never leaked in clear text
 * (authenticator-app seeds). Output is base64(iv || ciphertext+tag).
 */
@Slf4j
@Component
public class SecretCipher {

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKey key;

    public SecretCipher(AuthProperties properties) {
        this.key = resolveKey(properties);
    }

    private static SecretKey resolveKey(AuthProperties properties) {
        if (StringUtils.hasText(properties.encryptionKey())) {
            byte[] raw = Base64.getDecoder().decode(properties.encryptionKey().trim());
            if (raw.length != 16 && raw.length != 24 && raw.length != 32) {
                throw new IllegalStateException("AUTH_ENCRYPTION_KEY must decode to 16, 24 or 32 bytes");
            }
            return new SecretKeySpec(raw, "AES");
        }
        if (StringUtils.hasText(properties.jwtSecret())) {
            // Domain-separated derivation, so the JWT key itself is never used for encryption
            return new SecretKeySpec(sha256("agc-secret-cipher:" + properties.jwtSecret().trim()), "AES");
        }
        log.warn("Neither AUTH_ENCRYPTION_KEY nor JWT_SECRET is set: using a random encryption key. "
                + "Authenticator-app 2FA will stop working for every user after a restart.");
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        return new SecretKeySpec(random, "AES");
    }

    public String encrypt(String plaintext) {
        try {
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    public String decrypt(String encoded) {
        try {
            byte[] data = Base64.getDecoder().decode(encoded);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, data, 0, IV_BYTES));
            return new String(cipher.doFinal(data, IV_BYTES, data.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Stored secret can't be decrypted (was the encryption key changed?)", e);
        }
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
