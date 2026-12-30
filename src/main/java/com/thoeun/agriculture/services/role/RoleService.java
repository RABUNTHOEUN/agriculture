package com.thoeun.agriculture.services.role;

import com.thoeun.agriculture.dto.role.RoleRequest;
import com.thoeun.agriculture.dto.role.RoleResponse;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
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
import java.util.Set;
import java.util.TreeSet;

/**
 * Role CRUD. Built-in roles can't be renamed or deleted; SUPER_ADMIN can't be changed at
 * all. Non-super-admins can only put permissions they hold themselves into a role.
 */
@Service
@RequiredArgsConstructor
public class RoleService {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<RoleResponse> list() {
        return roleRepository.findAll().stream()
                // Built-in roles first (most powerful first), then custom roles by name
                .sorted(Comparator.comparing((Role r) -> !r.isSystem())
                        .thenComparing(r -> -r.getPermissions().size())
                        .thenComparing(Role::getName))
                .map(r -> RoleResponse.from(r, roleRepository.countUsers(r)))
                .toList();
    }

    @Transactional(readOnly = true)
    public RoleResponse get(Long roleId) {
        Role role = getRole(roleId);
        return RoleResponse.from(role, roleRepository.countUsers(role));
    }

    @Transactional
    public RoleResponse create(Long actingUserId, RoleRequest request) {
        String name = normalize(request.name());
        if (roleRepository.existsByName(name)) {
            throw new AlreadyExistsException("A role named " + name + " already exists");
        }
        Set<String> permissions = validPermissions(request.permissions());
        requireHeldBy(getUser(actingUserId), permissions);
        Role role = roleRepository.save(Role.builder()
                .name(name)
                .description(trimToNull(request.description()))
                .permissions(permissions)
                .build());
        return RoleResponse.from(role, 0);
    }

    @Transactional
    public RoleResponse update(Long actingUserId, Long roleId, RoleRequest request) {
        Role role = getRole(roleId);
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
        requireHeldBy(getUser(actingUserId), added);

        role.setName(name);
        role.setDescription(trimToNull(request.description()));
        role.setPermissions(permissions);
        // Users' permissions are read from the database per request, so this applies immediately
        Role saved = roleRepository.save(role);
        return RoleResponse.from(saved, roleRepository.countUsers(saved));
    }

    @Transactional
    public void delete(Long roleId) {
        Role role = getRole(roleId);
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
