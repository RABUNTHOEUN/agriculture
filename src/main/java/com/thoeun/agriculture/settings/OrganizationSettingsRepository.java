package com.thoeun.agriculture.settings;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrganizationSettingsRepository extends JpaRepository<OrganizationSettings, Long> {

    // The tenant filter limits this to the current organization's row
    Optional<OrganizationSettings> findFirstBy();
}
