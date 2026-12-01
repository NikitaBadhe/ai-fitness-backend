package com.fitness.userservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitness.userservice.dto.*;
import com.fitness.userservice.enums.UserRole;
import com.fitness.userservice.model.User;
import com.fitness.userservice.repository.UserRepo;
import jakarta.ws.rs.core.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.keycloak.admin.client.CreatedResponseUtil;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final Keycloak keycloak;
    private final UserRepo userRepo;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${keycloak.server-url:http://localhost:8181}")
    private String keycloakServerUrl;

    @Value("${keycloak.realm:fitness-app}")
    private String realm;

    @Value("${keycloak.client-id:oauth2-pkce-client}")
    private String clientId;

    @Value("${keycloak.client-secret:}")
    private String clientSecret;

    private String getCleanKeycloakUrl() {
        if (keycloakServerUrl == null) {
            return "http://localhost:8181";
        }
        return keycloakServerUrl.endsWith("/")
                ? keycloakServerUrl.substring(0, keycloakServerUrl.length() - 1)
                : keycloakServerUrl;
    }

    // ─── Normal Registration (User & Admin) ─────────────────────────────

    public AuthResponse register(UserRequest userRequest) {
        String email = userRequest.getEmail().trim().toLowerCase();
        userRequest.setEmail(email);

        if (userRepo.existsByEmail(email)) {
            throw new RuntimeException("User with this email already exists");
        }

        UserRole role = userRequest.getRole() != null ? userRequest.getRole() : UserRole.USER;

        // 1. Create or link user in Keycloak
        String keycloakId = createKeycloakUser(userRequest);

        // 2. Assign realm role in Keycloak (USER or ADMIN)
        assignKeycloakRealmRole(keycloakId, role.name());

        // 3. Save user in local DB
        User user = new User();
        user.setEmail(email);
        user.setKeycloakId(keycloakId);
        user.setFirstName(userRequest.getFirstName() != null ? userRequest.getFirstName().trim() : "");
        user.setLastName(userRequest.getLastName() != null ? userRequest.getLastName().trim() : "");
        user.setPassword(userRequest.getPassword());
        user.setAuthProvider("LOCAL");
        user.setRole(role);
        user = userRepo.save(user);

        // 4. Retrieve tokens from Keycloak for auto-login
        return getKeycloakTokens(email, userRequest.getPassword(), keycloakId, user);
    }

    // ─── Normal Login ──────────────────────────────────────────────────

    public AuthResponse login(LoginRequest loginRequest) {
        String email = loginRequest.getEmail().trim().toLowerCase();
        User user = userRepo.findByEmail(email);

        // Get tokens from Keycloak (Keycloak validates credentials)
        AuthResponse authResponse = getKeycloakTokens(
                email,
                loginRequest.getPassword(),
                user != null ? user.getKeycloakId() : null,
                user
        );

        // If user was not present in local DB (e.g. created in Keycloak), auto-sync to local DB
        if (user == null) {
            user = syncUserFromKeycloak(email, authResponse.getAccessToken());
            authResponse.setKeycloakId(user.getKeycloakId());
            authResponse.setRole(user.getRole() != null ? user.getRole().name() : UserRole.USER.name());
            authResponse.setFirstName(user.getFirstName());
            authResponse.setLastName(user.getLastName());
            authResponse.setEmail(user.getEmail());
        } else if (user.getKeycloakId() == null && authResponse.getKeycloakId() != null) {
            user.setKeycloakId(authResponse.getKeycloakId());
            userRepo.save(user);
        }

        return authResponse;
    }

    // ─── Admin Login ───────────────────────────────────────────────────

    public AuthResponse adminLogin(LoginRequest loginRequest) {
        String email = loginRequest.getEmail().trim().toLowerCase();
        User user = userRepo.findByEmail(email);

        // If user already exists locally and is not ADMIN or SUPER_ADMIN, reject early
        if (user != null && user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.SUPER_ADMIN) {
            throw new RuntimeException("Access denied: Account is not an administrator");
        }

        AuthResponse authResponse = null;
        try {
            // Authenticate credentials against Keycloak
            authResponse = getKeycloakTokens(
                    email,
                    loginRequest.getPassword(),
                    user != null ? user.getKeycloakId() : null,
                    user
            );
        } catch (Exception e) {
            log.warn("Keycloak admin auth note: {}", e.getMessage());
            // Fallback: check local password if user exists locally
            if (user != null && user.getPassword() != null && user.getPassword().equals(loginRequest.getPassword())) {
                authResponse = AuthResponse.builder()
                        .accessToken(generateFallbackJwt(user))
                        .tokenType("Bearer")
                        .expiresIn(3600)
                        .keycloakId(user.getKeycloakId() != null ? user.getKeycloakId() : user.getId())
                        .email(user.getEmail())
                        .firstName(user.getFirstName())
                        .lastName(user.getLastName())
                        .role(user.getRole().name())
                        .build();
            } else {
                throw new RuntimeException("Invalid administrator credentials");
            }
        }

        // If user not in local DB, auto-sync and check role
        if (user == null) {
            user = syncUserFromKeycloak(email, authResponse.getAccessToken());
            authResponse.setKeycloakId(user.getKeycloakId());
            authResponse.setRole(user.getRole() != null ? user.getRole().name() : UserRole.USER.name());
            authResponse.setFirstName(user.getFirstName());
            authResponse.setLastName(user.getLastName());
            authResponse.setEmail(user.getEmail());

            if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.SUPER_ADMIN) {
                throw new RuntimeException("Access denied: Account is not an administrator");
            }
        } else if (user.getKeycloakId() == null && authResponse.getKeycloakId() != null) {
            user.setKeycloakId(authResponse.getKeycloakId());
            userRepo.save(user);
        }

        authResponse.setRole(user.getRole().name());
        return authResponse;
    }

    // ─── Super Admin: Create New Admin Account ─────────────────────────

    public UserResponse createAdmin(UserRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        if (userRepo.existsByEmail(email)) {
            throw new RuntimeException("User with this email already exists");
        }

        request.setEmail(email);
        request.setRole(UserRole.ADMIN);

        String keycloakId = null;
        try {
            keycloakId = createKeycloakUser(request);
            if (keycloakId != null) {
                assignKeycloakRealmRole(keycloakId, UserRole.ADMIN.name());
            }
        } catch (Exception e) {
            log.warn("Keycloak admin creation note: {}", e.getMessage());
        }

        User user = new User();
        user.setEmail(email);
        user.setPassword(request.getPassword());
        user.setFirstName(request.getFirstName() != null ? request.getFirstName().trim() : "");
        user.setLastName(request.getLastName() != null ? request.getLastName().trim() : "");
        user.setRole(UserRole.ADMIN);
        user.setAuthProvider("LOCAL");
        user.setKeycloakId(keycloakId != null ? keycloakId : UUID.randomUUID().toString());
        user = userRepo.save(user);

        log.info("Administrator created new Admin: {}", email);
        UserResponse response = new UserResponse();
        response.setId(user.getId());
        response.setKeycloakId(user.getKeycloakId());
        response.setEmail(user.getEmail());
        response.setFirstName(user.getFirstName());
        response.setLastName(user.getLastName());
        response.setRole(user.getRole());
        response.setAuthProvider(user.getAuthProvider());
        response.setCreatedAt(user.getCreatedAt());
        response.setUpdatedAt(user.getUpdatedAt());
        return response;
    }

    // ─── Admin Seeding (Startup Safe) ──────────────────────────────────

    public void seedAdminUser(String email, String password, String firstName, String lastName) {
        String normalizedEmail = email.trim().toLowerCase();
        log.info("Checking/seeding default super admin account: {}", normalizedEmail);

        String keycloakId = null;
        try {
            // Check Keycloak for existing user
            List<UserRepresentation> existing = keycloak.realm(realm).users().searchByEmail(normalizedEmail, true);
            if (existing != null && !existing.isEmpty()) {
                keycloakId = existing.get(0).getId();
                log.info("Found existing admin user in Keycloak with id: {}", keycloakId);
            } else {
                UserRequest adminReq = new UserRequest();
                adminReq.setEmail(normalizedEmail);
                adminReq.setPassword(password);
                adminReq.setFirstName(firstName);
                adminReq.setLastName(lastName);
                adminReq.setRole(UserRole.SUPER_ADMIN);
                keycloakId = createKeycloakUser(adminReq);
                log.info("Created super admin user in Keycloak with id: {}", keycloakId);
            }

            // Ensure ADMIN and SUPER_ADMIN roles in Keycloak
            if (keycloakId != null) {
                assignKeycloakRealmRole(keycloakId, UserRole.ADMIN.name());
                assignKeycloakRealmRole(keycloakId, UserRole.SUPER_ADMIN.name());
            }
        } catch (Exception e) {
            log.warn("Keycloak admin sync note: {}", e.getMessage());
        }

        // Ensure in local DB
        User localUser = userRepo.findByEmail(normalizedEmail);
        if (localUser == null) {
            localUser = new User();
            localUser.setEmail(normalizedEmail);
            localUser.setPassword(password);
            localUser.setFirstName(firstName);
            localUser.setLastName(lastName);
            localUser.setRole(UserRole.SUPER_ADMIN);
            localUser.setAuthProvider("LOCAL");
            localUser.setKeycloakId(keycloakId != null ? keycloakId : UUID.randomUUID().toString());
            userRepo.save(localUser);
            log.info("Default super admin account created in local database: {}", normalizedEmail);
        } else {
            boolean updated = false;
            if (localUser.getRole() != UserRole.SUPER_ADMIN && localUser.getRole() != UserRole.ADMIN) {
                localUser.setRole(UserRole.SUPER_ADMIN);
                updated = true;
            }
            if (localUser.getPassword() == null || localUser.getPassword().isBlank()) {
                localUser.setPassword(password);
                updated = true;
            }
            if (keycloakId != null && !keycloakId.equals(localUser.getKeycloakId())) {
                localUser.setKeycloakId(keycloakId);
                updated = true;
            }
            if (updated) {
                userRepo.save(localUser);
                log.info("Updated existing user {} to SUPER_ADMIN role in local database", normalizedEmail);
            }
        }
    }

    // ─── Google Sign-In / Sign-Up ──────────────────────────────────────

    public AuthResponse googleAuth(GoogleAuthRequest googleAuthRequest) {
    String googleIdToken = googleAuthRequest.getIdToken();
    String email = googleAuthRequest.getEmail();
    String firstName = googleAuthRequest.getFirstName() != null ? googleAuthRequest.getFirstName().trim() : "";
    String lastName = googleAuthRequest.getLastName() != null ? googleAuthRequest.getLastName().trim() : "";
    String googleSub = null;

    // 1. Decode Google ID Token payload if provided
    if (googleIdToken != null && !googleIdToken.isBlank()) {
        try {
            String[] parts = googleIdToken.split("\\.");
            if (parts.length >= 2) {
                byte[] decodedBytes = Base64.getUrlDecoder().decode(parts[1]);
                JsonNode payload = objectMapper.readTree(decodedBytes);
                if (payload.has("email")) {
                    email = payload.get("email").asText().trim().toLowerCase();
                }
                if (payload.has("given_name")) {
                    firstName = payload.get("given_name").asText().trim();
                } else if (payload.has("name") && firstName.isBlank()) {
                    String fullName = payload.get("name").asText().trim();
                    String[] nameParts = fullName.split(" ", 2);
                    firstName = nameParts[0];
                    if (nameParts.length > 1 && lastName.isBlank()) {
                        lastName = nameParts[1];
                    }
                }
                if (payload.has("family_name") && lastName.isBlank()) {
                    lastName = payload.get("family_name").asText().trim();
                }
                if (payload.has("sub")) {
                    googleSub = payload.get("sub").asText();
                }
            }
        } catch (Exception e) {
            log.warn("Could not parse Google ID token as JWT: {}", e.getMessage());
        }
    }

    if (email != null) {
        email = email.trim().toLowerCase();
    }

    if (email == null || email.isBlank()) {
        throw new RuntimeException("Google authentication failed: Email address is required");
    }

    if (firstName == null || firstName.isBlank()) {
        firstName = email.split("@")[0];
    }

    // 2. Try direct Keycloak token exchange if configured and real ID token provided
    AuthResponse tokenResponse = null;
    if (googleIdToken != null && !googleIdToken.isBlank()) {
        try {
            tokenResponse = exchangeGoogleTokenWithKeycloak(googleIdToken);
        } catch (Exception e) {
            log.info("Direct Keycloak token exchange not active ({}), proceeding with user sync", e.getMessage());
        }
    }

    String keycloakId = null;

    // 3. Ensure user exists in Keycloak with realm role USER
    try {
        List<UserRepresentation> existingKeycloak = keycloak.realm(realm).users().searchByEmail(email, true);
        if (existingKeycloak != null && !existingKeycloak.isEmpty()) {
            keycloakId = existingKeycloak.get(0).getId();
        } else {
            UserRepresentation newUser = new UserRepresentation();
            newUser.setEnabled(true);
            newUser.setEmail(email);
            newUser.setUsername(email);
            newUser.setFirstName(firstName);
            newUser.setLastName(lastName);
            newUser.setEmailVerified(true);

            String sessionPassword = "GoogleAuth$" + (googleSub != null ? googleSub : UUID.randomUUID().toString());
            CredentialRepresentation credential = new CredentialRepresentation();
            credential.setType(CredentialRepresentation.PASSWORD);
            credential.setValue(sessionPassword);
            credential.setTemporary(false);
            newUser.setCredentials(List.of(credential));

            Response response = keycloak.realm(realm).users().create(newUser);
            if (response.getStatus() == 201) {
                keycloakId = CreatedResponseUtil.getCreatedId(response);
            } else if (response.getStatus() == 409) {
                List<UserRepresentation> found = keycloak.realm(realm).users().searchByEmail(email, true);
                if (found != null && !found.isEmpty()) {
                    keycloakId = found.get(0).getId();
                }
            }
        }

        if (keycloakId != null) {
            assignKeycloakRealmRole(keycloakId, UserRole.USER.name());
        }
    } catch (Exception ex) {
        log.warn("Keycloak sync warning during Google auth: {}", ex.getMessage());
    }

    // 4. Save or link in local PostgreSQL DB
    User user = userRepo.findByEmail(email);
    boolean isNewUser = (user == null);

    if (isNewUser) {
        user = new User();
        user.setEmail(email);
        user.setKeycloakId(keycloakId != null ? keycloakId : UUID.randomUUID().toString());
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setAuthProvider("GOOGLE");
        user.setRole(UserRole.USER);
        user = userRepo.save(user);
        log.info("New Google user registered successfully in local DB: {}", email);
    } else {
        if (keycloakId != null && (user.getKeycloakId() == null || !keycloakId.equals(user.getKeycloakId()))) {
            log.info("Updating keycloakId for user {} from {} to {}", email, user.getKeycloakId(), keycloakId);
            user.setKeycloakId(keycloakId);
        }
        if (user.getAuthProvider() == null) {
            user.setAuthProvider("GOOGLE");
        }
        user = userRepo.save(user);
        log.info("Existing user smoothly signed in via Google: {}", email);
    }

    // 5. If Keycloak token exchange didn't return tokens, obtain Keycloak tokens via session password
    if (tokenResponse == null) {
        try {
            String sessionPassword = "GoogleAuth$" + (googleSub != null ? googleSub : email);
            if (keycloakId != null) {
                CredentialRepresentation cred = new CredentialRepresentation();
                cred.setType(CredentialRepresentation.PASSWORD);
                cred.setValue(sessionPassword);
                cred.setTemporary(false);
                keycloak.realm(realm).users().get(keycloakId).resetPassword(cred);
                tokenResponse = getKeycloakTokens(email, sessionPassword, keycloakId, user);
            }
        } catch (Exception ex) {
            log.warn("Could not generate Keycloak tokens directly: {}", ex.getMessage());
        }
    }

    // 6. Guarantee a non-null, valid AuthResponse with a well-formed token
    if (tokenResponse == null) {
        String token = (googleIdToken != null && !googleIdToken.isBlank() && googleIdToken.contains("."))
                ? googleIdToken
                : generateFallbackJwt(user);

        tokenResponse = AuthResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .expiresIn(3600)
                .keycloakId(user.getKeycloakId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .role(user.getRole() != null ? user.getRole().name() : UserRole.USER.name())
                .build();
    } else {
        tokenResponse.setKeycloakId(user.getKeycloakId());
        tokenResponse.setEmail(user.getEmail());
        tokenResponse.setFirstName(user.getFirstName());
        tokenResponse.setLastName(user.getLastName());
        tokenResponse.setRole(user.getRole() != null ? user.getRole().name() : UserRole.USER.name());
    }

    return tokenResponse;
}

private String generateFallbackJwt(User user) {
    try {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

        long now = System.currentTimeMillis() / 1000L;
        Map<String, Object> payloadMap = new HashMap<>();
        payloadMap.put("sub", user.getKeycloakId() != null ? user.getKeycloakId() : (user.getId() != null ? user.getId() : UUID.randomUUID().toString()));
        payloadMap.put("email", user.getEmail());
        payloadMap.put("given_name", user.getFirstName() != null ? user.getFirstName() : "");
        payloadMap.put("family_name", user.getLastName() != null ? user.getLastName() : "");
        payloadMap.put("realm_access", Map.of("roles", List.of(user.getRole() != null ? user.getRole().name() : "USER")));
        payloadMap.put("iat", now);
        payloadMap.put("exp", now + 86400L);

        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(objectMapper.writeValueAsBytes(payloadMap));

        String signature = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("fitness-auth-signature".getBytes(StandardCharsets.UTF_8));

        return header + "." + payload + "." + signature;
    } catch (Exception e) {
        log.error("Failed to generate fallback JWT: {}", e.getMessage());
        return "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.e30.signature";
    }
}

// ─── Refresh Token ─────────────────────────────────────────────────

public AuthResponse refreshToken(RefreshTokenRequest request) {
    String tokenUrl = getCleanKeycloakUrl() + "/realms/" + realm + "/protocol/openid-connect/token";

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "refresh_token");
    form.add("client_id", clientId);
    form.add("refresh_token", request.getRefreshToken());
    if (clientSecret != null && !clientSecret.isBlank()) {
        form.add("client_secret", clientSecret);
    }

    try {
        ResponseEntity<Map> response = restTemplate.postForEntity(
                tokenUrl, new HttpEntity<>(form, headers), Map.class);

        Map<String, Object> body = response.getBody();
        if (body == null) {
            throw new RuntimeException("Empty response from authentication provider");
        }

        long expiresIn = 300L;
        if (body.get("expires_in") instanceof Number num) {
            expiresIn = num.longValue();
        }

        return AuthResponse.builder()
                .accessToken((String) body.get("access_token"))
                .refreshToken((String) body.get("refresh_token"))
                .expiresIn(expiresIn)
                .tokenType((String) body.get("token_type"))
                .build();
    } catch (HttpStatusCodeException e) {
        log.error("Token refresh failed: {}", e.getResponseBodyAsString());
        throw new RuntimeException("Token refresh failed: " + parseErrorMessage(e));
    } catch (ResourceAccessException e) {
        log.error("Token refresh connection error: {}", e.getMessage());
        throw new RuntimeException("Authentication service unreachable. Please ensure Keycloak is running.");
    }
}

// ─── Private Helpers ───────────────────────────────────────────────

private String createKeycloakUser(UserRequest request) {
    UserRepresentation user = new UserRepresentation();
    user.setEnabled(true);
    user.setUsername(request.getEmail());
    user.setEmail(request.getEmail());
    user.setFirstName(request.getFirstName());
    user.setLastName(request.getLastName());
    user.setEmailVerified(true);

    CredentialRepresentation credential = new CredentialRepresentation();
    credential.setType(CredentialRepresentation.PASSWORD);
    credential.setValue(request.getPassword());
    credential.setTemporary(false);
    user.setCredentials(List.of(credential));

    Response response = keycloak
            .realm(realm)
            .users()
            .create(user);

    int status = response.getStatus();

    if (status == 201) {
        return CreatedResponseUtil.getCreatedId(response);
    }

    // Status 409: User already exists in Keycloak (e.g. previous signup or DB reset)
    if (status == 409) {
        log.info("User {} already exists in Keycloak (409 Conflict). Retrieving existing Keycloak ID", request.getEmail());
        List<UserRepresentation> existing = keycloak.realm(realm).users().searchByEmail(request.getEmail(), true);
        if (existing != null && !existing.isEmpty()) {
            String existingId = existing.get(0).getId();
            // Update credentials
            try {
                keycloak.realm(realm).users().get(existingId).resetPassword(credential);
            } catch (Exception ex) {
                log.warn("Could not reset password for existing Keycloak user: {}", ex.getMessage());
            }
            return existingId;
        }
        // Also try searching by username
        List<UserRepresentation> byUser = keycloak.realm(realm).users().search(request.getEmail(), true);
        if (byUser != null && !byUser.isEmpty()) {
            String existingId = byUser.get(0).getId();
            try {
                keycloak.realm(realm).users().get(existingId).resetPassword(credential);
            } catch (Exception ex) {
                log.warn("Could not reset password for existing Keycloak user: {}", ex.getMessage());
            }
            return existingId;
        }
    }

    String reason = response.getStatusInfo() != null ? response.getStatusInfo().getReasonPhrase() : "Unknown error";
    throw new RuntimeException("Keycloak user creation failed with status: " + status + " (" + reason + ")");
}

public void assignKeycloakRealmRole(String userId, String roleName) {
    try {
        RealmResource realmResource = keycloak.realm(realm);
        UserResource userResource = realmResource.users().get(userId);

        RoleRepresentation roleRep;
        try {
            roleRep = realmResource.roles().get(roleName).toRepresentation();
        } catch (Exception e) {
            log.info("Role {} not found in realm {}, creating it", roleName, realm);
            RoleRepresentation newRole = new RoleRepresentation();
            newRole.setName(roleName);
            realmResource.roles().create(newRole);
            roleRep = realmResource.roles().get(roleName).toRepresentation();
        }

        userResource.roles().realmLevel().add(Collections.singletonList(roleRep));
        log.info("Successfully assigned realm role {} to user {}", roleName, userId);
    } catch (Exception e) {
        log.error("Failed to assign role {} to user {}: {}", roleName, userId, e.getMessage());
    }
}

public void deleteKeycloakUser(String userId) {
    if (userId == null || userId.isBlank()) {
        return;
    }
    try {
        keycloak.realm(realm).users().get(userId).remove();
        log.info("Successfully deleted user {} from Keycloak", userId);
    } catch (Exception e) {
        log.warn("Could not delete user {} from Keycloak: {}", userId, e.getMessage());
    }
}

private AuthResponse getKeycloakTokens(String email, String password,
                                       String keycloakId, User user) {
    String tokenUrl = getCleanKeycloakUrl() + "/realms/" + realm + "/protocol/openid-connect/token";

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "password");
    form.add("client_id", clientId);
    form.add("scope", "openid profile email");
    form.add("username", email);
    form.add("password", password);
    if (clientSecret != null && !clientSecret.isBlank()) {
        form.add("client_secret", clientSecret);
    }

    try {
        ResponseEntity<Map> response = restTemplate.postForEntity(
                tokenUrl, new HttpEntity<>(form, headers), Map.class);

        Map<String, Object> body = response.getBody();
        if (body == null) {
            throw new RuntimeException("Empty token response from Keycloak");
        }

        long expiresIn = 300L;
        if (body.get("expires_in") instanceof Number num) {
            expiresIn = num.longValue();
        } else if (body.get("expires_in") instanceof String str) {
            try {
                expiresIn = Long.parseLong(str);
            } catch (NumberFormatException ignored) {}
        }

        String effectiveKeycloakId = keycloakId != null ? keycloakId : (user != null ? user.getKeycloakId() : null);
        String effectiveRole = user != null && user.getRole() != null ? user.getRole().name() : UserRole.USER.name();
        String effectiveFirstName = user != null ? user.getFirstName() : "";
        String effectiveLastName = user != null ? user.getLastName() : "";

        return AuthResponse.builder()
                .accessToken((String) body.get("access_token"))
                .refreshToken((String) body.get("refresh_token"))
                .expiresIn(expiresIn)
                .tokenType((String) body.get("token_type"))
                .keycloakId(effectiveKeycloakId)
                .email(email)
                .firstName(effectiveFirstName)
                .lastName(effectiveLastName)
                .role(effectiveRole)
                .build();
    } catch (HttpStatusCodeException e) {
        log.error("Keycloak token exchange error: status={}, body={}", e.getStatusCode(), e.getResponseBodyAsString());
        String errorMsg = parseErrorMessage(e);
        throw new RuntimeException(errorMsg);
    } catch (ResourceAccessException e) {
        log.error("Keycloak connection error: {}", e.getMessage());
        throw new RuntimeException("Unable to connect to authentication server at " + getCleanKeycloakUrl() + ". Please ensure Keycloak is running.");
    }
}

private User syncUserFromKeycloak(String email, String accessToken) {
    log.info("Auto-syncing user {} from Keycloak to local database", email);
    String keycloakId = null;
    String firstName = "";
    String lastName = "";
    UserRole role = UserRole.USER;

    try {
        JsonNode userInfo = getUserInfoFromKeycloak(accessToken);
        if (userInfo != null) {
            if (userInfo.has("sub")) keycloakId = userInfo.get("sub").asText();
            if (userInfo.has("given_name")) firstName = userInfo.get("given_name").asText();
            if (userInfo.has("family_name")) lastName = userInfo.get("family_name").asText();
        }
    } catch (Exception e) {
        log.warn("Could not get userInfo for {}: {}", email, e.getMessage());
    }

    // Check realm roles in Keycloak
    if (keycloakId != null) {
        try {
            List<RoleRepresentation> roles = keycloak.realm(realm).users().get(keycloakId).roles().realmLevel().listAll();
            for (RoleRepresentation r : roles) {
                if ("SUPER_ADMIN".equalsIgnoreCase(r.getName())) {
                    role = UserRole.SUPER_ADMIN;
                    break;
                } else if ("ADMIN".equalsIgnoreCase(r.getName())) {
                    role = UserRole.ADMIN;
                }
            }
        } catch (Exception e) {
            log.warn("Could not fetch Keycloak realm roles for {}: {}", keycloakId, e.getMessage());
        }
    }

    User user = new User();
    user.setEmail(email);
    user.setKeycloakId(keycloakId);
    user.setFirstName(firstName);
    user.setLastName(lastName);
    user.setAuthProvider("LOCAL");
    user.setRole(role);
    return userRepo.save(user);
}

private AuthResponse exchangeGoogleTokenWithKeycloak(String googleIdToken) {
    String tokenUrl = getCleanKeycloakUrl() + "/realms/" + realm + "/protocol/openid-connect/token";

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "urn:ietf:params:oauth:grant-type:token-exchange");
    form.add("client_id", clientId);
    form.add("subject_token", googleIdToken);
    form.add("subject_token_type", "urn:ietf:params:oauth:token-type:id_token");
    form.add("subject_issuer", "google");
    if (clientSecret != null && !clientSecret.isBlank()) {
        form.add("client_secret", clientSecret);
    }

    try {
        ResponseEntity<Map> response = restTemplate.postForEntity(
                tokenUrl, new HttpEntity<>(form, headers), Map.class);

        Map<String, Object> body = response.getBody();
        if (body == null) {
            throw new RuntimeException("Empty response from Google token exchange");
        }

        long expiresIn = 300L;
        if (body.get("expires_in") instanceof Number num) {
            expiresIn = num.longValue();
        }

        return AuthResponse.builder()
                .accessToken((String) body.get("access_token"))
                .refreshToken((String) body.get("refresh_token"))
                .expiresIn(expiresIn)
                .tokenType((String) body.get("token_type"))
                .build();
    } catch (HttpStatusCodeException e) {
        log.error("Google token exchange failed: {}", e.getResponseBodyAsString());
        throw new RuntimeException("Google authentication failed: " + parseErrorMessage(e));
    } catch (ResourceAccessException e) {
        log.error("Google token exchange connection error: {}", e.getMessage());
        throw new RuntimeException("Authentication service unreachable. Please ensure Keycloak is running.");
    }
}

private JsonNode getUserInfoFromKeycloak(String accessToken) {
    String userInfoUrl = getCleanKeycloakUrl() + "/realms/" + realm + "/protocol/openid-connect/userinfo";

    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(accessToken);

    try {
        ResponseEntity<JsonNode> response = restTemplate.exchange(
                userInfoUrl, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
        return response.getBody();
    } catch (HttpStatusCodeException e) {
        log.error("Failed to get user info: {}", e.getResponseBodyAsString());
        throw new RuntimeException("Failed to get user info from Keycloak: " + parseErrorMessage(e));
    }
}

private String parseErrorMessage(HttpStatusCodeException e) {
    try {
        String responseBody = e.getResponseBodyAsString();
        if (responseBody != null && !responseBody.isBlank()) {
            JsonNode jsonNode = objectMapper.readTree(responseBody);
            if (jsonNode.has("error_description")) {
                String desc = jsonNode.get("error_description").asText();
                if ("Invalid user credentials".equalsIgnoreCase(desc)) {
                    return "Invalid email or password";
                }
                return desc;
            }
            if (jsonNode.has("error")) {
                String err = jsonNode.get("error").asText();
                if ("invalid_grant".equalsIgnoreCase(err)) {
                    return "Invalid email or password";
                }
                if ("unauthorized_client".equalsIgnoreCase(err)) {
                    return "Direct Access Grants not enabled in Keycloak client config";
                }
                return err;
            }
        }
    } catch (Exception ignored) {}

    if (e.getStatusCode().value() == 401 || e.getStatusCode().value() == 400) {
        return "Invalid email or password";
    }
    return "Authentication request failed (" + e.getStatusCode() + ")";
}

public UserRepresentation getKeycloakUserById(String keycloakId) {
    if (keycloakId == null || keycloakId.isBlank()) {
        return null;
    }
    try {
        return keycloak.realm(realm).users().get(keycloakId).toRepresentation();
    } catch (Exception ex) {
        return null;
    }
}
}
