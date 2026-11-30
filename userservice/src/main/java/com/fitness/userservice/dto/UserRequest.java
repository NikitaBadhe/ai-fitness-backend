package com.fitness.userservice.dto;

import com.fitness.userservice.enums.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserRequest {

    @NotBlank(message = "email is required")
    @Email(message = "Invalid Email format")
    private String email;

    private String keycloakId;

    @NotBlank(message = "password is required")
    @Size(min=6, message = "password must have at least 6 characters")
    private String password;

    private String firstName;
    private String lastName;

    private UserRole role = UserRole.USER;
}
