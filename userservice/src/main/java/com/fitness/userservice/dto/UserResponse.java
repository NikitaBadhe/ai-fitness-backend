package com.fitness.userservice.dto;

import com.fitness.userservice.enums.UserRole;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class UserResponse {
    private String id;
    private String keycloakId;
    private String email;
    private String firstName;
    private String lastName;
    private UserRole role;
    private String authProvider;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
