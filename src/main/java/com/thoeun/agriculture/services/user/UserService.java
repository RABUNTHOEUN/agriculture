package com.thoeun.agriculture.services.user;

import com.thoeun.agriculture.dto.user.CreateUserRequest;
import com.thoeun.agriculture.dto.user.UserResponse;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
import com.thoeun.agriculture.repository.UserRepository;
import com.thoeun.agriculture.services.auth.AuthService;
import com.thoeun.agriculture.services.auth.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Admin-only user management. Guards against an admin locking everyone out:
 * admins can't demote, disable or delete themselves, and the last enabled admin
 * can't be removed.
 */
@Service
@RequiredArgsConstructor
public class UserService implements IUserService {

    private final UserRepository userRepository;
    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll(Sort.by("userId")).stream().map(UserResponse::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long userId) {
        return UserResponse.from(getUser(userId));
    }

    @Override
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        User user = authService.createUser(request.getUsername(), request.getEmail(), request.getPassword(),
                request.getFirstName(), request.getLastName(), request.getRoles());
        return UserResponse.from(user);
    }

    @Override
    @Transactional
    public UserResponse updateRoles(Long actingUserId, Long userId, Set<Role> roles) {
        User user = getUser(userId);
        boolean losesAdmin = user.getRoles().contains(Role.ADMIN) && !roles.contains(Role.ADMIN);
        if (losesAdmin) {
            if (Objects.equals(actingUserId, userId)) {
                throw new BadRequestException("You cannot remove your own ADMIN role");
            }
            ensureNotLastAdmin(user);
        }
        user.setRoles(new HashSet<>(roles));
        // Roles are read from the database on each request, so this applies immediately
        return UserResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public UserResponse updateStatus(Long actingUserId, Long userId, boolean enabled) {
        User user = getUser(userId);
        if (!enabled) {
            if (Objects.equals(actingUserId, userId)) {
                throw new BadRequestException("You cannot disable your own account");
            }
            ensureNotLastAdmin(user);
            user.setEnabled(false);
            authService.invalidateAllSessions(user);
        } else {
            user.setEnabled(true);
        }
        return UserResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public UserResponse unlock(Long userId) {
        User user = getUser(userId);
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
        ensureNotLastAdmin(user);
        refreshTokenService.deleteAll(user);
        userRepository.delete(user);
    }

    private void ensureNotLastAdmin(User user) {
        if (user.getRoles().contains(Role.ADMIN) && user.isEnabled()
                && userRepository.countByRolesContainingAndEnabledTrue(Role.ADMIN) <= 1) {
            throw new BadRequestException("Cannot remove the last active admin");
        }
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));
    }
}
