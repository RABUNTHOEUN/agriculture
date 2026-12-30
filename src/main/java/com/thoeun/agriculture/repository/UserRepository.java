package com.thoeun.agriculture.repository;

import com.thoeun.agriculture.models.User;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);

    List<User> findByOrganization_OrganizationId(Long organizationId, Sort sort);

    long countByOrganization_OrganizationId(Long organizationId);

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByWebauthnUserHandle(String webauthnUserHandle);

    boolean existsByUsername(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByUsernameAndUserIdNot(String username, Long userId);

    boolean existsByEmailIgnoreCaseAndUserIdNot(String email, Long userId);

    boolean existsByRoles_Name(String roleName);

    long countByRoles_NameAndEnabledTrue(String roleName);
}
