package com.fitness.userservice.service;

import com.fitness.userservice.dto.UserRequest;
import com.fitness.userservice.dto.UserResponse;
import com.fitness.userservice.model.User;
import com.fitness.userservice.repository.UserRepo;
import jakarta.ws.rs.core.Response;
import lombok.AllArgsConstructor;
import org.keycloak.admin.client.CreatedResponseUtil;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@AllArgsConstructor
public class UserService {
    private final UserRepo userRepo;
    private final Keycloak keycloak;
    public String createUser(UserRequest request) {

        UserRepresentation user = new UserRepresentation();

        user.setEnabled(true);
        user.setUsername(request.getEmail());
        user.setEmail(request.getEmail());
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());

        CredentialRepresentation credential =
                new CredentialRepresentation();

        credential.setType(CredentialRepresentation.PASSWORD);
        credential.setValue(request.getPassword());
        credential.setTemporary(false);

        user.setCredentials(List.of(credential));

        Response response = keycloak
                .realm("fitness-app")
                .users()
                .create(user);

        if (response.getStatus() != 201) {
            throw new RuntimeException("User creation failed");
        }

        return CreatedResponseUtil.getCreatedId(response);
    }

    public UserResponse register(UserRequest userRequest) {
        if(userRepo.existsByEmail(userRequest.getEmail())){
            return mapToResponse(userRepo.findByEmail(userRequest.getEmail()));
        }

        String keyClockId=createUser(userRequest);
        User user = new User();
        user.setEmail(userRequest.getEmail());
        user.setKeycloakId(keyClockId);
        user.setFirstName(userRequest.getFirstName());
        user.setLastName(userRequest.getLastName());
        user.setPassword(userRequest.getPassword());

        return mapToResponse(userRepo.save(user));
    }
    public List<User> getAllUsers() {
        return userRepo.findAll();
    }

    public User getUserById(String id) {
        return userRepo.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    public User updateUser(String id, UserRequest request) {

        User user = getUserById(id);

        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setEmail(request.getEmail());

        return userRepo.save(user);
    }

    public void deleteUser(String id) {
        userRepo.deleteById(id);
    }

    private UserResponse mapToResponse(User user) {
        UserResponse response = new UserResponse();
        response.setKeycloakId(user.getKeycloakId());
        response.setFirstName(user.getFirstName());
        response.setLastName(user.getLastName());
        response.setPassword(user.getPassword());
        response.setEmail(user.getEmail());
        response.setId(user.getId());
        response.setCreatedAt(user.getCreatedAt());
        response.setUpdatedAt(user.getUpdatedAt());

        return response;
    }

    public User getUserByEmail(String email) {
        return userRepo.findByEmail(email);
    }

    public Boolean existUserByKeycloakId(String id) {
       return userRepo.existsByKeycloakId(id);
    }

}
