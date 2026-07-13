package com.fitness.userservice.repository;

import com.fitness.userservice.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepo extends JpaRepository<User,String> {
    Boolean existsByEmail(String email);
    User findByEmail(String email);

    Boolean existsByKeycloakId(String id);
}
