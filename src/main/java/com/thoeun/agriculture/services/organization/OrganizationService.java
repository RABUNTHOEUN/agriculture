package com.thoeun.agriculture.services.organization;

import com.thoeun.agriculture.dto.organization.OrganizationRequest;
import com.thoeun.agriculture.dto.organization.OrganizationResponse;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.Organization;
import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.repository.UserRepository;
import com.thoeun.agriculture.services.auth.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Platform administration of organizations. Super admins only: on top of the
 * organizations:* permission, every call checks the SUPER_ADMIN role, so the
 * permission can't be handed to an org admin by mistake.
 */
@Service
@RequiredArgsConstructor
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final AuthService authService;
    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public List<OrganizationResponse> list(Long actingUserId) {
        requireSuperAdmin(actingUserId);
        Map<Long, Long> farms = farmCounts();
        return organizationRepository.findAll(Sort.by("name")).stream()
                .map(o -> OrganizationResponse.from(o, userRepository.countByOrganization_OrganizationId(o.getOrganizationId()),
                        farms.getOrDefault(o.getOrganizationId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public OrganizationResponse get(Long actingUserId, Long organizationId) {
        requireSuperAdmin(actingUserId);
        return toResponse(getOrganization(organizationId));
    }

    @Transactional
    public OrganizationResponse create(Long actingUserId, OrganizationRequest request) {
        requireSuperAdmin(actingUserId);
        String name = request.name().trim();
        if (organizationRepository.existsByName(name)) {
            throw new AlreadyExistsException("An organization with this name already exists");
        }
        Organization saved = organizationRepository.save(Organization.builder()
                .name(name)
                .description(trimToNull(request.description()))
                .active(request.active() == null || request.active())
                .build());
        return OrganizationResponse.from(saved, 0, 0);
    }

    @Transactional
    public OrganizationResponse update(Long actingUserId, Long organizationId, OrganizationRequest request) {
        requireSuperAdmin(actingUserId);
        Organization org = getOrganization(organizationId);
        String name = request.name().trim();
        if (organizationRepository.existsByNameAndOrganizationIdNot(name, organizationId)) {
            throw new AlreadyExistsException("An organization with this name already exists");
        }
        org.setName(name);
        org.setDescription(trimToNull(request.description()));
        if (request.active() != null && request.active() != org.isActive()) {
            org.setActive(request.active());
            if (!request.active()) {
                // Sign everyone out right away, not just at their next login
                userRepository.findByOrganization_OrganizationId(organizationId, Sort.unsorted())
                        .forEach(authService::invalidateAllSessions);
            }
        }
        return toResponse(organizationRepository.save(org));
    }

    @Transactional
    public void delete(Long actingUserId, Long organizationId) {
        requireSuperAdmin(actingUserId);
        Organization org = getOrganization(organizationId);
        long users = userRepository.countByOrganization_OrganizationId(organizationId);
        long farms = farmCounts().getOrDefault(organizationId, 0L);
        if (users > 0 || farms > 0) {
            throw new AlreadyExistsException("This organization still has " + users + " users and " + farms
                    + " farms. Disable it instead, or remove them first.");
        }
        jdbc.update("delete from role_permissions where role_id in (select role_id from roles where organization_id = ?)", organizationId);
        jdbc.update("delete from roles where organization_id = ?", organizationId);
        organizationRepository.delete(org);
    }

    // Farms are tenant-filtered in JPA; count them across organizations with plain SQL
    private Map<Long, Long> farmCounts() {
        Map<Long, Long> counts = new HashMap<>();
        jdbc.query("select organization_id, count(*) from farm group by organization_id",
                rs -> {
                    counts.put(rs.getLong(1), rs.getLong(2));
                });
        return counts;
    }

    private OrganizationResponse toResponse(Organization o) {
        return OrganizationResponse.from(o, userRepository.countByOrganization_OrganizationId(o.getOrganizationId()),
                farmCounts().getOrDefault(o.getOrganizationId(), 0L));
    }

    private void requireSuperAdmin(Long actingUserId) {
        User actor = userRepository.findById(actingUserId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!actor.hasRole(Role.SUPER_ADMIN)) {
            throw new AccessDeniedException("Only a super admin can manage organizations");
        }
    }

    private Organization getOrganization(Long id) {
        return organizationRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
