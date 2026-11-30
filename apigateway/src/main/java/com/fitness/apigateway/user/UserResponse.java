package com.fitness.apigateway.user;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class UserResponse {
    private String id;
    private String keycloakId;
    private String email;
    private String firstName;
    private String lastName;
    private String role;
    private String authProvider;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
