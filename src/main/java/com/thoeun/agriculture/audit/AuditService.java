package com.thoeun.agriculture.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.tenancy.TenantContext;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Explicit audit events (sign-ins, security settings, roles) and reading the log. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    public static final int MAX_LIMIT = 1000;

    private final AuditWriter writer;
    private final AuditLogRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Value("${app.audit.retention-days:365}")
    private int retentionDays;

    /**
     * An event about a user account. The actor is the signed-in user (e.g. an admin
     * resetting someone's 2FA), or the account itself when nobody is signed in yet (sign-in).
     */
    public void userEvent(User subject, String action, Map<String, Object> details) {
        boolean signedIn = AuditWriter.currentUser().isPresent();
        writer.write(new AuditWriter.Entry(action, "users", subject.getUserId(), subject.getUsername(), subject.organizationId(),
                details, signedIn ? null : subject.getUserId(), signedIn ? null : subject.getUsername()));
    }

    /** A sign-in attempt with an unknown name: no account, so it's only visible platform-wide. */
    public void unknownLogin(String identifier) {
        writer.write(new AuditWriter.Entry(AuditAction.LOGIN_FAILED, "users", null, identifier, null,
                Map.of("reason", "unknown account"), null, identifier));
    }

    public void event(String action, String resource, Long entityId, String summary, Long organizationId, Map<String, Object> details) {
        writer.write(new AuditWriter.Entry(action, resource, entityId, summary, organizationId, details, null, null));
    }

    public record Filter(String resource, Long entityId, String action, String actor, Instant from, Instant to, int limit) {
    }

    /** Newest first, within the organization being worked in (everything for a super admin at root). */
    @Transactional(readOnly = true)
    public List<AuditLogResponse> search(Filter filter) {
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (!TenantContext.isRoot()) {
                where.add(cb.equal(root.get("organizationId"), TenantContext.current()));
            }
            if (filter.resource() != null && !filter.resource().isBlank()) {
                where.add(cb.equal(root.get("resource"), filter.resource()));
            }
            if (filter.entityId() != null) {
                where.add(cb.equal(root.get("entityId"), filter.entityId()));
            }
            if (filter.action() != null && !filter.action().isBlank()) {
                where.add(cb.equal(root.get("action"), filter.action()));
            }
            if (filter.actor() != null && !filter.actor().isBlank()) {
                where.add(cb.like(cb.lower(root.get("actorUsername")), "%" + filter.actor().trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (filter.from() != null) {
                where.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), filter.from()));
            }
            if (filter.to() != null) {
                where.add(cb.lessThan(root.get("occurredAt"), filter.to()));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        int limit = Math.max(1, Math.min(filter.limit(), MAX_LIMIT));
        Sort newestFirst = Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("auditLogId"));
        return repository.findAll(spec, PageRequest.of(0, limit, newestFirst)).map(this::toResponse).getContent();
    }

    @Scheduled(cron = "0 45 2 * * *")
    @Transactional
    public void purgeOldEntries() {
        int deleted = repository.deleteOlderThan(clock.instant().minus(Duration.ofDays(retentionDays)));
        if (deleted > 0) {
            log.info("Purged {} audit log entries older than {} days", deleted, retentionDays);
        }
    }

    private AuditLogResponse toResponse(AuditLog log) {
        return new AuditLogResponse(log.getAuditLogId(), log.getOccurredAt(), log.getOrganizationId(), log.getActorId(),
                log.getActorUsername(), log.getAction(), log.getResource(), log.getEntityId(), log.getSummary(),
                parse(log.getChanges()), log.getIpAddress(), log.getUserAgent());
    }

    private JsonNode parse(String json) {
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    public record AuditLogResponse(Long auditLogId, Instant occurredAt, Long organizationId, Long actorId, String actorUsername,
                                   String action, String resource, Long entityId, String summary, JsonNode changes,
                                   String ipAddress, String userAgent) {
    }
}
