package com.thoeun.agriculture.iot.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.iot.model.IotDevice;
import com.thoeun.agriculture.iot.repository.IotDeviceRepository;
import com.thoeun.agriculture.iot.service.DeviceKeys;
import com.thoeun.agriculture.models.Organization;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.tenancy.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Authenticates hardware on {@code /api/v1/device/**} with the {@code X-Device-Key} header
 * (no JWT), then runs the request inside the device's organization. Created in
 * SecurityConfig, not a {@code @Component}, so it only runs inside the security chain.
 */
@RequiredArgsConstructor
public class DeviceAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Device-Key";
    public static final String DEVICE_ID_ATTRIBUTE = "iot.deviceId";

    private final IotDeviceRepository devices;
    private final OrganizationRepository organizations;
    private final ObjectMapper objectMapper;
    private final String devicePathPrefix;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().substring(request.getContextPath().length()).startsWith(devicePathPrefix);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getHeader(HEADER);
        if (key == null || !key.startsWith(DeviceKeys.PREFIX) || key.length() > 100) {
            reject(response, "Missing or malformed " + HEADER);
            return;
        }
        // Root context here: the key decides which organization this is
        IotDevice device = devices.findByApiKeyHash(DeviceKeys.hash(key)).orElse(null);
        if (device == null) {
            reject(response, "Unknown device key");
            return;
        }
        if (!device.isEnabled()) {
            reject(response, "This device is disabled");
            return;
        }
        boolean orgActive = organizations.findById(device.getOrganizationId()).map(Organization::isActive).orElse(false);
        if (!orgActive) {
            reject(response, "This device's organization is disabled");
            return;
        }
        request.setAttribute(DEVICE_ID_ATTRIBUTE, device.getDeviceId());
        TenantContext.set(device.getOrganizationId());
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), new ApiResponse(message, null));
    }
}
