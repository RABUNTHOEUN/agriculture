package com.thoeun.agriculture.services.user;

import com.thoeun.agriculture.audit.AuditAction;
import com.thoeun.agriculture.audit.AuditService;
import com.thoeun.agriculture.dto.user.CreateUserRequest;
import com.thoeun.agriculture.dto.user.UserResponse;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.Organization;
import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.repository.RoleRepository;
import com.thoeun.agriculture.repository.UserRepository;
import com.thoeun.agriculture.services.auth.AuthService;
import com.thoeun.agriculture.services.auth.PasskeyService;
import com.thoeun.agriculture.services.auth.RefreshTokenService;
import com.thoeun.agriculture.services.auth.TwoFactorService;
import com.thoeun.agriculture.tenancy.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * User management (permission-checked per endpoint by the security layer). On top of
 * that, it prevents privilege escalation and lock-outs:
 * <ul>
 *   <li>you can only grant roles whose permissions you hold yourself</li>
 *   <li>only super admins can grant SUPER_ADMIN or manage super admin accounts</li>
 *   <li>you can't manage a user who has permissions you lack</li>
 *   <li>nobody can change their own roles, or disable or delete themselves</li>
 *   <li>the last active super admin can't be disabled, deleted or demoted</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class UserService implements IUserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final OrganizationRepository organizationRepository;
    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;
    private final TwoFactorService twoFactorService;
    private final PasskeyService passkeyService;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers(Long actingUserId) {
        User actor = getUser(actingUserId);
        Sort sort = Sort.by("userId");
        List<User> users;
        if (!actor.hasRole(Role.SUPER_ADMIN)) {
            users = userRepository.findByOrganization_OrganizationId(actor.organizationId(), sort);
        } else if (TenantContext.isRoot()) {
            users = userRepository.findAll(sort);
        } else {
            // Super admin working in a selected organization
            users = userRepository.findByOrganization_OrganizationId(TenantContext.current(), sort);
        }
        return users.stream().map(UserResponse::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long actingUserId, Long userId) {
        User user = getUser(userId);
        requireVisible(getUser(actingUserId), user);
        return UserResponse.from(user);
    }

    @Override
    @Transactional
    public UserResponse createUser(Long actingUserId, CreateUserRequest request) {
        User actor = getUser(actingUserId);
        Set<String> names = normalizeRoleNames(request.getRoles());
        Organization organization;
        if (!actor.hasRole(Role.SUPER_ADMIN)) {
            organization = actor.getOrganization();
        } else if (names.contains(Role.SUPER_ADMIN)) {
            organization = null; // Super admins don't belong to an organization
        } else {
            Long orgId = request.getOrganizationId() != null ? request.getOrganizationId()
                    : TenantContext.isRoot() ? null : TenantContext.current();
            if (orgId == null) {
                throw new BadRequestException("Choose the organization this user belongs to");
            }
            organization = organizationRepository.findById(orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        }
        Set<Role> roles = resolveGrantableRoles(actor, names, organization);
        User user = authService.createUser(request.getUsername(), request.getEmail(), request.getPassword(),
                request.getFirstName(), request.getLastName(), roles, organization);
        auditService.userEvent(user, AuditAction.ROLES_CHANGED, Map.of("from", List.of(), "to", roleNames(roles)));
        return UserResponse.from(user);
    }

    @Override
    @Transactional
    public UserResponse updateDetails(Long actingUserId, Long userId, String username, String email, String firstName, String lastName) {
        User user = getUser(userId);
        guardTarget(getUser(actingUserId), user);
        if (username != null) {
            String cleanUsername = username.trim();
            if (userRepository.existsByUsernameAndUserIdNot(cleanUsername, userId)) {
                throw new AlreadyExistsException("Username is already taken");
            }
            user.setUsername(cleanUsername);
        }
        String cleanEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCaseAndUserIdNot(cleanEmail, userId)) {
            throw new AlreadyExistsException("Email is already registered");
        }
        user.setEmail(cleanEmail);
        user.setFirstName(trimToNull(firstName));
        user.setLastName(trimToNull(lastName));
        return UserResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public UserResponse updateRoles(Long actingUserId, Long userId, Set<String> roleNames) {
        if (Objects.equals(actingUserId, userId)) {
            throw new BadRequestException("You cannot change your own roles");
        }
        User actor = getUser(actingUserId);
        User user = getUser(userId);
        guardTarget(actor, user);
        Set<Role> roles = resolveGrantableRoles(actor, normalizeRoleNames(roleNames), user.getOrganization());
        if (roles.stream().anyMatch(r -> r.getName().equals(Role.SUPER_ADMIN)) && user.getOrganization() != null) {
            throw new BadRequestException("Super admins can't belong to an organization; create a separate super admin account");
        }
        boolean losesSuperAdmin = user.hasRole(Role.SUPER_ADMIN) && roles.stream().noneMatch(r -> r.getName().equals(Role.SUPER_ADMIN));
        if (losesSuperAdmin) {
            ensureNotLastSuperAdmin(user);
        }
        List<String> before = roleNames(user.getRoles());
        user.setRoles(new HashSet<>(roles));
        if (!before.equals(roleNames(roles))) {
            auditService.userEvent(user, AuditAction.ROLES_CHANGED, Map.of("from", before, "to", roleNames(roles)));
        }
        // Roles and permissions are read from the database on each request, so this applies immediately
        return UserResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public UserResponse updateStatus(Long actingUserId, Long userId, boolean enabled) {
        User user = getUser(userId);
        guardTarget(getUser(actingUserId), user);
        if (!enabled) {
            if (Objects.equals(actingUserId, userId)) {
                throw new BadRequestException("You cannot disable your own account");
            }
            ensureNotLastSuperAdmin(user);
            user.setEnabled(false);
            authService.invalidateAllSessions(user);
        } else {
            user.setEnabled(true);
        }
        return UserResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public UserResponse unlock(Long actingUserId, Long userId) {
        User user = getUser(userId);
        guardTarget(getUser(actingUserId), user);
        user.setLockedUntil(null);
        user.setFailedLoginAttempts(0);
        return UserResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public void deleteUser(Long actingUserId, Long userId) {
        if (Objects.equals(actingUserId, userId)) {
            throw new BadRequestException("You cannot delete your own account");
        }
        User user = getUser(userId);
        guardTarget(getUser(actingUserId), user);
        ensureNotLastSuperAdmin(user);
        refreshTokenService.deleteAll(user);
        twoFactorService.reset(user);
        passkeyService.deleteAll(user);
        userRepository.delete(user);
    }

    @Override
    @Transactional
    public UserResponse resetTwoFactor(Long actingUserId, Long userId) {
        User user = getUser(userId);
        guardTarget(getUser(actingUserId), user);
        twoFactorService.reset(user);
        auditService.userEvent(user, AuditAction.TWO_FACTOR_RESET, null);
        return UserResponse.from(user);
    }

    private static List<String> roleNames(Set<Role> roles) {
        return roles.stream().map(Role::getName).sorted().toList();
    }

    /** Other organizations' users are invisible: 404, so their existence isn't revealed. */
    private void requireVisible(User actor, User target) {
        if (!actor.hasRole(Role.SUPER_ADMIN) && !Objects.equals(actor.organizationId(), target.organizationId())) {
            throw new ResourceNotFoundException("User not found with ID: " + target.getUserId());
        }
    }

    /** Can {@code actor} manage {@code target} at all? Self-service is always allowed here. */
    private void guardTarget(User actor, User target) {
        if (Objects.equals(actor.getUserId(), target.getUserId()) || actor.hasRole(Role.SUPER_ADMIN)) {
            return;
        }
        requireVisible(actor, target);
        if (target.hasRole(Role.SUPER_ADMIN)) {
            throw new AccessDeniedException("Only a super admin can manage a super admin account");
        }
        if (!actor.permissions().containsAll(target.permissions())) {
            throw new AccessDeniedException("This user has permissions you don't have");
        }
    }

    private static Set<String> normalizeRoleNames(Set<String> names) {
        return names.stream().map(n -> n.trim().toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
    }

    /** Looks up roles by name and checks the actor may grant each of them to a member of {@code organization}. */
    private Set<Role> resolveGrantableRoles(User actor, Set<String> names, Organization organization) {
        Set<String> wanted = new HashSet<>(names);
        List<Role> roles = roleRepository.findByNameIn(wanted);
        if (roles.size() != wanted.size()) {
            Set<String> found = roles.stream().map(Role::getName).collect(Collectors.toSet());
            wanted.removeAll(found);
            throw new BadRequestException("Unknown role: " + String.join(", ", wanted));
        }
        Long orgId = organization == null ? null : organization.getOrganizationId();
        for (Role role : roles) {
            // An organization's custom roles can't be handed to another organization's users
            if (role.getOrganization() != null && !Objects.equals(role.getOrganization().getOrganizationId(), orgId)) {
                throw new BadRequestException("Unknown role: " + role.getName());
            }
        }
        if (!actor.hasRole(Role.SUPER_ADMIN)) {
            Set<String> mine = actor.permissions();
            for (Role role : roles) {
                if (role.getName().equals(Role.SUPER_ADMIN)) {
                    throw new AccessDeniedException("Only a super admin can grant SUPER_ADMIN");
                }
                if (!mine.containsAll(role.getPermissions())) {
                    throw new AccessDeniedException("You can't grant " + role.getName() + ": it has permissions you don't have");
                }
            }
        }
        return new HashSet<>(roles);
    }

    private void ensureNotLastSuperAdmin(User user) {
        if (user.hasRole(Role.SUPER_ADMIN) && user.isEnabled()
                && userRepository.countByRoles_NameAndEnabledTrue(Role.SUPER_ADMIN) <= 1) {
            throw new BadRequestException("Cannot remove the last active super admin");
        }
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));
    }
}
