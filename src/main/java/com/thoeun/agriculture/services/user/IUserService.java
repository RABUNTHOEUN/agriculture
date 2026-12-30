package com.thoeun.agriculture.services.user;

import com.thoeun.agriculture.dto.user.CreateUserRequest;
import com.thoeun.agriculture.dto.user.UserResponse;
import com.thoeun.agriculture.models.Role;

import java.util.List;
import java.util.Set;

public interface IUserService {
    List<UserResponse> getAllUsers();

    UserResponse getUserById(Long userId);

    UserResponse createUser(CreateUserRequest request);

    UserResponse updateRoles(Long actingUserId, Long userId, Set<Role> roles);

    UserResponse updateStatus(Long actingUserId, Long userId, boolean enabled);

    UserResponse unlock(Long userId);

    void deleteUser(Long actingUserId, Long userId);
}
