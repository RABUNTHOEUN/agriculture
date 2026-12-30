package com.thoeun.agriculture.repository;

import com.thoeun.agriculture.models.Role;
import com.thoeun.agriculture.models.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByUsername(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRolesContaining(Role role);

    long countByRolesContainingAndEnabledTrue(Role role);
}
