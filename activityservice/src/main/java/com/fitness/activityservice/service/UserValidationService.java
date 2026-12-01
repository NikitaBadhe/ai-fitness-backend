package com.fitness.activityservice.service;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Service
@AllArgsConstructor
@Slf4j
public class UserValidationService {

    private final WebClient userServiceWebClient;

    public Boolean validateUser(String id){
        if (id == null || id.isBlank()) {
            return false;
        }
        try {
            log.info("calling user service for id {}", id);
            Boolean result = userServiceWebClient.get()
                    .uri("/api/users/validate/{id}", id)
                    .retrieve()
                    .bodyToMono(Boolean.class)
                    .block();
            return Boolean.TRUE.equals(result);
        } catch (Exception ex) {
            log.warn("Failed to validate user id {} with user-service: {}", id, ex.getMessage());
            return false;
        }
    }
}
