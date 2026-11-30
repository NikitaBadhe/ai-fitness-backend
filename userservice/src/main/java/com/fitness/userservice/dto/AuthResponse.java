package com.fitness.userservice.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {

    @JsonProperty("access_token")
    @JsonAlias("accessToken")
    private String accessToken;

    @JsonProperty("refresh_token")
    @JsonAlias("refreshToken")
    private String refreshToken;

    @JsonProperty("expires_in")
    @JsonAlias("expiresIn")
    private long expiresIn;

    @JsonProperty("token_type")
    @JsonAlias("tokenType")
    private String tokenType;

    private String keycloakId;
    private String email;
    private String firstName;
    private String lastName;
    private String role;
}
