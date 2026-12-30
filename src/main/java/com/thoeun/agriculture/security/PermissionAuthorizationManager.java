package com.thoeun.agriculture.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.function.Supplier;

/**
 * Maps every {@code /api/v1/<resource>/...} request to one permission and checks the
 * caller holds it: GET → read, POST → create, PUT → update, DELETE → delete.
 * A few POST actions on existing users (unlock, reset-2fa) count as updates.
 * Unknown resources are denied, so a new controller must be added to the catalog.
 */
public class PermissionAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    private final String apiPrefix;

    public PermissionAuthorizationManager(String apiPrefix) {
        this.apiPrefix = apiPrefix;
    }

    @Override
    public AuthorizationDecision check(Supplier<Authentication> authentication, RequestAuthorizationContext context) {
        Authentication auth = authentication.get();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof UserDetailsImpl)) {
            return new AuthorizationDecision(false);
        }
        String required = requiredPermission(context.getRequest());
        if (required == null) {
            return new AuthorizationDecision(false);
        }
        boolean granted = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(required::equals);
        return new AuthorizationDecision(granted);
    }

    String requiredPermission(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!path.startsWith(apiPrefix + "/")) {
            return null;
        }
        String[] segments = path.substring(apiPrefix.length() + 1).split("/");
        String resource = segments[0];
        if (!PermissionCatalog.isResource(resource)) {
            return null;
        }
        String action = switch (request.getMethod()) {
            case "GET", "HEAD" -> "read";
            case "POST" -> isActionOnExisting(segments) ? "update" : "create";
            case "PUT", "PATCH" -> "update";
            case "DELETE" -> "delete";
            default -> null;
        };
        return action == null ? null : resource + ":" + action;
    }

    // POST /users/{id}/unlock, POST /users/{id}/reset-2fa: changes to an existing record
    private static boolean isActionOnExisting(String[] segments) {
        return segments.length >= 3;
    }
}
