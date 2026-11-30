package com.fitness.userservice.config;

import com.fitness.userservice.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdminInitializer implements CommandLineRunner {

    private final AuthService authService;

    @Value("${admin.default-email:admin@fitness.com}")
    private String adminEmail;

    @Value("${admin.default-password:Admin@12345}")
    private String adminPassword;

    @Value("${admin.first-name:System}")
    private String firstName;

    @Value("${admin.last-name:Admin}")
    private String lastName;

    @Override
    public void run(String... args) {
        try {
            authService.seedAdminUser(adminEmail, adminPassword, firstName, lastName);
        } catch (Exception e) {
            log.warn("Automatic admin seeding skipped: {}", e.getMessage());
        }
    }
}
