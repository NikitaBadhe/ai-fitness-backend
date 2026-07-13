package com.fitness.apigateway.filters;

import com.fitness.apigateway.user.UserRequest;
import com.fitness.apigateway.user.UserService;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.text.ParseException;



@Component
@Slf4j
public class KeycloakUserSyncFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {

        String path = exchange.getRequest().getURI().getPath();

        // Public APIs
        if (path.startsWith("/api/users/register")
                || path.startsWith("/api/users/login")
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

        ServerHttpRequest mutatedRequest = exchange.getRequest()
                .mutate()
                .header("X-USER-ID", request.getKeycloakId())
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

            return request;

        } catch (Exception e) {
            log.error("Unable to parse JWT", e);
            return null;
        }
    }
}
//
//@Component
//@Slf4j
//@RequiredArgsConstructor
//public class KeycloakUserSyncFilter implements WebFilter {
//
//    private final UserService userService;
//
//    @Override
//    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
//        String path = exchange.getRequest().getURI().getPath();
//
//        if (path.startsWith("/api/users/register")) {
//            return chain.filter(exchange);
//        }
//
//        String userId = exchange.getRequest().getHeaders().getFirst("X-USER-ID");
//        String token = exchange.getRequest().getHeaders().getFirst("Authorization");
//        UserRequest request = getUserRequest(token);
//        if (userId == null) {
//            userId = request.getKeycloakId();
//        }
//        if (userId != null && token != null) {
//            String finalUserId = userId;
//            return userService.validateUser(userId).flatMap(exist -> {
//                if (!exist) {
//                    if (request != null) {
//                        return userService.registerUser(request).then(Mono.empty());
//                    } else {
//                        return Mono.empty();
//                    }
//                } else {
//                    log.info("User already exist skipping Sync !");
//                    return Mono.empty();
//                }
//            }).then(Mono.defer(() -> {
//                ServerHttpRequest mutateRequest = exchange.getRequest().mutate()
//                        .header("X-User-ID", finalUserId).build();
//                return chain.filter(exchange.mutate().request(mutateRequest).build());
//            }));
//        }
//
//        return chain.filter(exchange);
//    }
//
//    private UserRequest getUserRequest(String token) {
//
//        if (token == null || token.isBlank()) {
//            return null;
//        }
//        try {
//            String tokenWithoutBearer = token.replace("Bearer ", "").trim();
//            SignedJWT signedJWT = SignedJWT.parse(tokenWithoutBearer);
//            JWTClaimsSet claimsSet = signedJWT.getJWTClaimsSet();
//            UserRequest userRequest = new UserRequest();
//            userRequest.setEmail(claimsSet.getClaimAsString("email"));
//            userRequest.setKeycloakId(claimsSet.getClaimAsString("sub"));
//            userRequest.setPassword("dummy@123123");
//            userRequest.setFirstName(claimsSet.getClaimAsString("preferred_username"));
//            userRequest.setLastName(claimsSet.getClaimAsString("family_name"));
//            return userRequest;
//        } catch (ParseException e) {
//            throw new RuntimeException(e);
//        }
//    }
//}
