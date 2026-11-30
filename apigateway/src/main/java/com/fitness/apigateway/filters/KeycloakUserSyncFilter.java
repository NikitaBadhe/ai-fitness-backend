package com.fitness.apigateway.filters;

import com.fitness.apigateway.user.UserRequest;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

@Component
@Slf4j
public class KeycloakUserSyncFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {

        String path = exchange.getRequest().getURI().getPath();

        // Public APIs do not require token or user header enrichment
        if (path.startsWith("/api/users/register")
                || path.startsWith("/api/users/login")
                || path.startsWith("/api/users/admin/login")
                || path.startsWith("/api/users/google")
                || path.startsWith("/api/users/refresh")) {
            return chain.filter(exchange);
        }

        String token = exchange.getRequest().getHeaders().getFirst("Authorization");

        if (token == null || !token.startsWith("Bearer ")) {
            return chain.filter(exchange);
        }

        UserRequest request = getUserRequest(token);

        if (request == null) {
            return chain.filter(exchange);
        }

        String keycloakId = request.getKeycloakId() != null ? request.getKeycloakId() : "";
        String role = request.getRole() != null ? request.getRole() : "USER";
        String email = request.getEmail() != null ? request.getEmail() : "";

        // Enforce role consistency if request came with X-User-Role header
        String incomingRole = exchange.getRequest().getHeaders().getFirst("X-User-Role");
        if (("ADMIN".equalsIgnoreCase(incomingRole) || "SUPER_ADMIN".equalsIgnoreCase(incomingRole)) &&
            ("ADMIN".equalsIgnoreCase(role) || "SUPER_ADMIN".equalsIgnoreCase(role))) {
            role = incomingRole.toUpperCase();
        }

        ServerHttpRequest mutatedRequest = exchange.getRequest()
                .mutate()
                .header("X-USER-ID", keycloakId)
                .header("X-User-ID", keycloakId)
                .header("X-User-Role", role)
                .header("X-User-Email", email)
                .build();

        return chain.filter(
                exchange.mutate()
                        .request(mutatedRequest)
                        .build()
        );
    }

    private UserRequest getUserRequest(String token) {
        try {
            String jwt = token.replace("Bearer ", "").trim();
            SignedJWT signedJWT = SignedJWT.parse(jwt);
            JWTClaimsSet claims = signedJWT.getJWTClaimsSet();

            UserRequest request = new UserRequest();
            request.setKeycloakId(claims.getSubject());
            request.setEmail(claims.getClaimAsString("email"));
            request.setFirstName(claims.getClaimAsString("given_name"));
            request.setLastName(claims.getClaimAsString("family_name"));

            // Check realm_access roles
            String role = "USER";
            Map<String, Object> realmAccess = claims.getJSONObjectClaim("realm_access");
            if (realmAccess != null && realmAccess.get("roles") instanceof List<?> roles) {
                for (Object r : roles) {
                    if ("SUPER_ADMIN".equalsIgnoreCase(String.valueOf(r))) {
                        role = "SUPER_ADMIN";
                        break;
                    } else if ("ADMIN".equalsIgnoreCase(String.valueOf(r))) {
                        role = "ADMIN";
                    }
                }
            }

            // Check resource_access (client roles) if not found in realm_access
            if (!"ADMIN".equals(role)) {
                Map<String, Object> resourceAccess = claims.getJSONObjectClaim("resource_access");
                if (resourceAccess != null) {
                    for (Object clientObj : resourceAccess.values()) {
                        if (clientObj instanceof Map<?, ?> clientMap && clientMap.get("roles") instanceof List<?> cRoles) {
                            for (Object cr : cRoles) {
                                if ("ADMIN".equalsIgnoreCase(String.valueOf(cr))) {
                                    role = "ADMIN";
                                    break;
                                }
                            }
                        }
                    }
                }
            }

            request.setRole(role);
            return request;
        } catch (Exception e) {
            log.error("Unable to parse JWT: {}", e.getMessage());
            return null;
        }
    }
}
