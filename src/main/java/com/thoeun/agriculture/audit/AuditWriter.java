package com.thoeun.agriculture.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.security.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;

/**
 * Inserts audit rows over JDBC. Spring hands JdbcTemplate the connection of the current
 * transaction, so an entry commits or rolls back together with the change it describes,
 * and writing it doesn't touch the Hibernate session that is being flushed.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuditWriter {

    private static final String INSERT = "insert into audit_log (occurred_at, organization_id, actor_id, actor_username, action, "
            + "resource_type, entity_id, summary, changes, ip_address, user_agent) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /** When actorId is null the signed-in user is the actor (none for system or device activity). */
    public record Entry(String action, String resource, Long entityId, String summary, Long organizationId,
                        Map<String, Object> changes, Long actorId, String actorUsername) {
    }

    public void write(Entry entry) {
        Long actorId = entry.actorId();
        String actorUsername = entry.actorUsername();
        if (actorId == null) {
            Optional<UserDetailsImpl> user = currentUser();
            actorId = user.map(UserDetailsImpl::getId).orElse(null);
            actorUsername = user.map(UserDetailsImpl::getUsername).orElse(actorUsername);
        }
        HttpServletRequest request = currentRequest();
        try {
            jdbc.update(INSERT,
                    Timestamp.from(clock.instant()),
                    entry.organizationId(),
                    actorId,
                    truncate(actorUsername, 100),
                    entry.action(),
                    entry.resource(),
                    entry.entityId(),
                    truncate(entry.summary(), 255),
                    toJson(entry.changes()),
                    request == null ? null : truncate(clientIp(request), 64),
                    request == null ? null : truncate(request.getHeader("User-Agent"), 255));
        } catch (DataAccessException e) {
            // Never fail the user's action because the audit row couldn't be written
            log.error("Couldn't write audit entry {} {} {}", entry.action(), entry.resource(), entry.entityId(), e);
        }
    }

    static Optional<UserDetailsImpl> currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof UserDetailsImpl user ? Optional.of(user) : Optional.empty();
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes ? attributes.getRequest() : null;
    }

    // The dashboard calls the API server-to-server and forwards the browser's address in
    // X-Forwarded-For. Clients can set that header too, so treat the value as informational.
    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String toJson(Map<String, Object> changes) {
        if (changes == null || changes.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(changes);
        } catch (JsonProcessingException e) {
            log.warn("Couldn't serialize audit changes", e);
            return null;
        }
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
