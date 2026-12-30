package com.thoeun.agriculture.services.auth;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds the server side of an in-progress WebAuthn ceremony (the challenge) between
 * the "options" and "verify" calls. Entries are single-use and expire after 5 minutes.
 * In-memory: with several API instances, use sticky sessions or move this to the DB.
 */
@Component
public class WebAuthnCeremonyStore {

    private static final Duration TTL = Duration.ofMinutes(5);

    private record Entry(Object request, Long userId, Instant expiresAt) {
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    /** @param userId the user registering a passkey, or null for a sign-in ceremony */
    public String put(Object request, Long userId) {
        Instant now = Instant.now();
        entries.values().removeIf(e -> e.expiresAt().isBefore(now));
        String id = UUID.randomUUID().toString();
        entries.put(id, new Entry(request, userId, now.plus(TTL)));
        return id;
    }

    /** Removes and returns the request if it exists, hasn't expired, has the right type and belongs to userId. */
    public <T> Optional<T> take(String id, Class<T> type, Long userId) {
        Entry entry = id == null ? null : entries.remove(id);
        if (entry == null || entry.expiresAt().isBefore(Instant.now()) || !type.isInstance(entry.request())) {
            return Optional.empty();
        }
        if (userId != null ? !userId.equals(entry.userId()) : entry.userId() != null) {
            return Optional.empty();
        }
        return Optional.of(type.cast(entry.request()));
    }
}
