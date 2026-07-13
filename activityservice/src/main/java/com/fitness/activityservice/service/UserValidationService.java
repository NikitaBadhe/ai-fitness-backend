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

    public Boolean validateUser(@PathVariable String id){
        try {
            log.info("calling user service for id {}",id);
            return userServiceWebClient.get().uri("/api/users/validate/{id}",id).retrieve().bodyToMono(Boolean.class).block();
        }catch (WebClientResponseException ex){
            ex.printStackTrace();
        }
        return false;
    }
}
