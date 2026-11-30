package com.fitness.userservice.model;

import com.fitness.userservice.enums.UserRole;
import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name="users")
@Data
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    private String keycloakId;

    @Column(unique = true)
    private String email;

    @Column(nullable = true)
    private String password;

    private String firstName;
    private String lastName;

    @Column(name = "auth_provider")
    private String authProvider = "LOCAL";   // LOCAL or GOOGLE

    @Enumerated(EnumType.STRING)
    private UserRole role = UserRole.USER;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (authProvider == null) {
            authProvider = "LOCAL";
        }
        if (role == null) {
            role = UserRole.USER;
        }
    }
}
