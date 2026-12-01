package com.fitness.userservice.service;

import com.fitness.userservice.dto.UserRequest;
import com.fitness.userservice.dto.UserResponse;
import com.fitness.userservice.enums.UserRole;
import com.fitness.userservice.model.User;
import com.fitness.userservice.repository.UserRepo;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Slf4j
public class UserService {
    private final UserRepo userRepo;
    private final AuthService authService;

    public List<UserResponse> getAllUsers() {
        return userRepo.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public UserResponse getUserById(String id) {
        User user = userRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + id));
        return mapToResponse(user);
    }

    public UserResponse getUserByKeycloakId(String keycloakId) {
        User user = userRepo.findAll().stream()
                .filter(u -> keycloakId.equals(u.getKeycloakId()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("User not found with keycloak id: " + keycloakId));
        return mapToResponse(user);
    }

    public UserResponse updateUser(String id, UserRequest request) {
        User user = userRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + id));

        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setEmail(request.getEmail());
        if (request.getRole() != null) {
            user.setRole(request.getRole());
        }
        return mapToResponse(userRepo.save(user));
    }

    public UserResponse updateUserRole(String id, UserRole newRole) {
        User user = userRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + id));

        user.setRole(newRole);
        User saved = userRepo.save(user);

        // Sync role to Keycloak if keycloakId is present
        if (saved.getKeycloakId() != null) {
            authService.assignKeycloakRealmRole(saved.getKeycloakId(), newRole.name());
        }

        return mapToResponse(saved);
    }

    public void deleteUser(String id) {
        User user = userRepo.findById(id)
                .orElseGet(() -> userRepo.findAll().stream()
                        .filter(u -> id.equals(u.getKeycloakId()) || id.equalsIgnoreCase(u.getEmail()))
                        .findFirst()
                        .orElse(null));

        if (user == null) {
            throw new RuntimeException("User not found with id: " + id);
        }

        if (user.getRole() == UserRole.SUPER_ADMIN) {
            throw new RuntimeException("Cannot delete Super Admin account");
        }

        if (user.getKeycloakId() != null && !user.getKeycloakId().isBlank()) {
            authService.deleteKeycloakUser(user.getKeycloakId());
        }

        userRepo.delete(user);
        log.info("User {} (id: {}) successfully deleted by admin", user.getEmail(), user.getId());
    }

    public UserResponse getUserByEmail(String email) {
        User user = userRepo.findByEmail(email);
        if (user == null) {
            throw new RuntimeException("User not found with email: " + email);
        }
        return mapToResponse(user);
    }

    public Boolean existUserByKeycloakId(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        if (userRepo.existsByKeycloakId(id)) {
            return true;
        }
        if (userRepo.existsById(id)) {
            return true;
        }

        // Fallback: check Keycloak directly and auto-heal stale keycloakId in local DB
        try {
            UserRepresentation rep = authService.getKeycloakUserById(id);
            if (rep != null) {
                if (rep.getEmail() != null) {
                    User localUser = userRepo.findByEmail(rep.getEmail());
                    if (localUser != null) {
                        localUser.setKeycloakId(id);
                        userRepo.save(localUser);
                        log.info("Auto-synced stale keycloakId for user {} to {}", rep.getEmail(), id);
                    }
                }
                return true;
            }
        } catch (Exception ex) {
            log.warn("Keycloak validation fallback check for id {}: {}", id, ex.getMessage());
        }

        return false;
    }

    public UserResponse mapToResponse(User user) {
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
}
