package com.fitness.userservice.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum UserRole {
    USER,
    ADMIN,
    SUPER_ADMIN;

    @JsonCreator
    public static UserRole fromString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return USER;
        }
        for (UserRole role : UserRole.values()) {
            if (role.name().equalsIgnoreCase(value.trim())) {
                return role;
            }
        }
        return USER;
    }

    public boolean isAdmin() {
        return this == ADMIN || this == SUPER_ADMIN;
    }
}
