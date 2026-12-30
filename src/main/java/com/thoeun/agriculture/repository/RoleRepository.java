package com.thoeun.agriculture.repository;

import com.thoeun.agriculture.models.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByName(String name);

    List<Role> findByNameIn(Collection<String> names);

    boolean existsByName(String name);

    @Query("select count(u) from User u join u.roles r where r = :role")
    long countUsers(@Param("role") Role role);

    @Query("select count(u) from User u join u.roles r where r = :role and u.organization.organizationId = :organizationId")
    long countUsersInOrganization(@Param("role") Role role, @Param("organizationId") Long organizationId);
}
