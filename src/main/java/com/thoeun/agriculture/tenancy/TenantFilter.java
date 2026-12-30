package com.thoeun.agriculture.tenancy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.security.PermissionCatalog;
import com.thoeun.agriculture.security.UserDetailsImpl;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Picks the organization for this request, after authentication:
 * <ul>
 *   <li>regular users: always their own organization (no override possible)</li>
 *   <li>super admins: the {@code X-Organization-Id} header, or root (all organizations, read-only
 *   for farm data) without it</li>
 * </ul>
 * Created in SecurityConfig, not a {@code @Component}, so it only runs inside the security chain.
 */
@RequiredArgsConstructor
public class TenantFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Organization-Id";

    private final OrganizationRepository organizations;
    private final ObjectMapper objectMapper;
    private final String apiPrefix;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserDetailsImpl user)) {
            // Anonymous: only public endpoints, none of which touch farm data
            chain.doFilter(request, response);
            return;
        }

        Long tenant;
        if (user.isSuperAdmin()) {
            String header = request.getHeader(HEADER);
            if (header == null || header.isBlank()) {
                if (isFarmDataWrite(request)) {
                    reject(response, "Select an organization first");
                    return;
                }
                tenant = TenantContext.ROOT;
            } else {
                try {
                    tenant = Long.valueOf(header.trim());
                } catch (NumberFormatException e) {
                    reject(response, "Invalid organization");
                    return;
                }
                if (!organizations.existsById(tenant)) {
                    reject(response, "Unknown organization");
                    return;
                }
            }
        } else {
            tenant = user.getOrganizationId() == null ? TenantContext.NONE : user.getOrganizationId();
        }

        TenantContext.set(tenant);
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    // In root mode Hibernate can't know which organization a new record belongs to
    private boolean isFarmDataWrite(HttpServletRequest request) {
        if ("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()) || "OPTIONS".equals(request.getMethod())) {
            return false;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!path.startsWith(apiPrefix + "/")) {
            return false;
        }
        return PermissionCatalog.isFarmData(path.substring(apiPrefix.length() + 1).split("/")[0]);
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), new ApiResponse(message, null));
    }
}
