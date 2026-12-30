package com.thoeun.agriculture.dto.organization;

import com.thoeun.agriculture.models.Organization;

import java.time.Instant;

public record OrganizationResponse(Long organizationId, String name, String description, boolean active,
                                   long userCount, long farmCount, Instant createdAt) {
    public static OrganizationResponse from(Organization o, long userCount, long farmCount) {
        return new OrganizationResponse(o.getOrganizationId(), o.getName(), o.getDescription(), o.isActive(),
                userCount, farmCount, o.getCreatedAt());
    }
}
