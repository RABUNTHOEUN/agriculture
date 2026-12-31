package com.thoeun.agriculture.services.role;

import com.thoeun.agriculture.audit.AuditAction;
import com.thoeun.agriculture.audit.AuditService;
import com.thoeun.agriculture.dto.role.RoleRequest;
import com.thoeun.agriculture.dto.role.RoleResponse;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.Organization;
import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.repository.RoleRepository;
import com.thoeun.agriculture.repository.UserRepository;
import com.thoeun.agriculture.security.PermissionCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Role CRUD. Built-in roles can't be renamed or deleted; SUPER_ADMIN can't be changed at
 * all. Non-super-admins can only put permissions they hold themselves into a role, only
 * see shared roles plus their organization's, and only change their organization's.
 */
@Service
@RequiredArgsConstructor
public class RoleService {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<RoleResponse> list(Long actingUserId) {
        User actor = getUser(actingUserId);
        return roleRepository.findAll().stream()
                .filter(r -> isVisible(actor, r))
                // Built-in roles first (most powerful first), then custom roles by name
                .sorted(Comparator.comparing((Role r) -> !r.isSystem())
                        .thenComparing(r -> -r.getPermissions().size())
                        .thenComparing(Role::getName))
                .map(r -> RoleResponse.from(r, countUsers(actor, r)))
                .toList();
    }

    @Transactional(readOnly = true)
    public RoleResponse get(Long actingUserId, Long roleId) {
        User actor = getUser(actingUserId);
        Role role = getVisibleRole(actor, roleId);
        return RoleResponse.from(role, countUsers(actor, role));
    }

    @Transactional
    public RoleResponse create(Long actingUserId, RoleRequest request) {
        String name = normalize(request.name());
        if (roleRepository.existsByName(name)) {
            throw new AlreadyExistsException("A role named " + name + " already exists");
        }
        Set<String> permissions = validPermissions(request.permissions());
        User actor = getUser(actingUserId);
        requireHeldBy(actor, permissions);
        // Org admins' roles belong to their organization; super admins choose (none = every organization)
        Organization organization = actor.hasRole(Role.SUPER_ADMIN)
                ? (request.organizationId() == null ? null : organizationRepository.findById(request.organizationId())
                        .orElseThrow(() -> new ResourceNotFoundException("Organization not found")))
                : actor.getOrganization();
        Role role = roleRepository.save(Role.builder()
                .name(name)
                .description(trimToNull(request.description()))
                .permissions(permissions)
                .organization(organization)
                .build());
        auditPermissions(role, permissions, Set.of());
        return RoleResponse.from(role, 0);
    }

    @Transactional
    public RoleResponse update(Long actingUserId, Long roleId, RoleRequest request) {
        User actor = getUser(actingUserId);
        Role role = getManageableRole(actor, roleId);
        if (role.isLocked()) {
            throw new BadRequestException(role.getName() + " is built in and always has every permission");
        }
        String name = normalize(request.name());
        if (!name.equals(role.getName())) {
            if (role.isSystem()) {
                throw new BadRequestException("Built-in roles can't be renamed");
            }
            if (roleRepository.existsByName(name)) {
                throw new AlreadyExistsException("A role named " + name + " already exists");
            }
        }
        Set<String> permissions = validPermissions(request.permissions());
        // Removing permissions is always allowed; adding requires holding them
        Set<String> added = new HashSet<>(permissions);
        added.removeAll(role.getPermissions());
        requireHeldBy(actor, added);

        Set<String> removed = new HashSet<>(role.getPermissions());
        removed.removeAll(permissions);
        auditPermissions(role, added, removed);

        role.setName(name);
        role.setDescription(trimToNull(request.description()));
        role.setPermissions(permissions);
        // Users' permissions are read from the database per request, so this applies immediately
        Role saved = roleRepository.save(role);
        return RoleResponse.from(saved, countUsers(actor, saved));
    }

    /** Permissions are a collection, which the entity audit listener doesn't see. */
    private void auditPermissions(Role role, Set<String> added, Set<String> removed) {
        if (added.isEmpty() && removed.isEmpty()) {
            return;
        }
        Long organizationId = role.getOrganization() == null ? null : role.getOrganization().getOrganizationId();
        auditService.event(AuditAction.PERMISSIONS_CHANGED, "roles", role.getRoleId(), role.getName(), organizationId,
                Map.of("added", added.stream().sorted().toList(), "removed", removed.stream().sorted().toList()));
    }

    @Transactional
    public void delete(Long actingUserId, Long roleId) {
        Role role = getManageableRole(getUser(actingUserId), roleId);
        if (role.isSystem()) {
            throw new BadRequestException("Built-in roles can't be deleted");
        }
        long users = roleRepository.countUsers(role);
        if (users > 0) {
            throw new AlreadyExistsException("This role is assigned to " + users + (users == 1 ? " user" : " users")
                    + ". Remove it from them first.");
        }
        roleRepository.delete(role);
    }

    /** Built-in and platform-wide roles, plus the actor's own organization's roles (super admins: all). */
    private static boolean isVisible(User actor, Role role) {
        return actor.hasRole(Role.SUPER_ADMIN) || role.getOrganization() == null
                || role.getOrganization().getOrganizationId().equals(actor.organizationId());
    }

    private Role getVisibleRole(User actor, Long roleId) {
        Role role = getRole(roleId);
        if (!isVisible(actor, role)) {
            throw new ResourceNotFoundException("Role not found");
        }
        return role;
    }

    /** Shared roles (built-in or platform-wide) affect every organization, so only super admins change them. */
    private Role getManageableRole(User actor, Long roleId) {
        Role role = getVisibleRole(actor, roleId);
        if (!actor.hasRole(Role.SUPER_ADMIN) && role.getOrganization() == null) {
            throw new AccessDeniedException("Shared roles can only be changed by a super admin. Create a custom role instead.");
        }
        return role;
    }

    // Org admins only see how many of their own users hold a shared role
    private long countUsers(User actor, Role role) {
        return actor.hasRole(Role.SUPER_ADMIN)
                ? roleRepository.countUsers(role)
                : roleRepository.countUsersInOrganization(role, actor.organizationId());
    }

    private void requireHeldBy(User actor, Set<String> permissions) {
        if (actor.hasRole(Role.SUPER_ADMIN)) {
            return;
        }
        Set<String> missing = new TreeSet<>(permissions);
        missing.removeAll(actor.permissions());
        if (!missing.isEmpty()) {
            throw new AccessDeniedException("You can't grant permissions you don't have: " + String.join(", ", missing));
        }
    }

    private static Set<String> validPermissions(Set<String> requested) {
        Set<String> unknown = new TreeSet<>(requested);
        unknown.removeAll(PermissionCatalog.ALL);
        if (!unknown.isEmpty()) {
            throw new BadRequestException("Unknown permission: " + String.join(", ", unknown));
        }
        return new HashSet<>(requested);
    }

    private static String normalize(String name) {
        return name.trim().toUpperCase(Locale.ROOT);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Role getRole(Long roleId) {
        return roleRepository.findById(roleId).orElseThrow(() -> new ResourceNotFoundException("Role not found"));
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
