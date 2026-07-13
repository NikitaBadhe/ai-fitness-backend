package com.fitness.userservice.controller;

import com.fitness.userservice.dto.UserRequest;
import com.fitness.userservice.dto.UserResponse;
import com.fitness.userservice.model.User;
import com.fitness.userservice.service.UserService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@AllArgsConstructor
public class UserController {
    private UserService userService;

    @PostMapping("/register")
    public ResponseEntity<UserResponse> registerUser( @Valid @RequestBody UserRequest userRequest){
        return ResponseEntity.ok(userService.register(userRequest));
    }
    @GetMapping("/{id}")
    public ResponseEntity<User> getUserById(
            @PathVariable String id) {

        return ResponseEntity.ok(userService.getUserById(id));
    }

    @GetMapping("/validate/{id}")
    public ResponseEntity<Boolean> existUserById(
            @PathVariable String id) {

        return ResponseEntity.ok(userService.existUserByKeycloakId(id));
    }
    @GetMapping("/by-email")
    public ResponseEntity<User> getUserByEmail(
            @RequestParam String email) {

        return ResponseEntity.ok(userService.getUserByEmail(email));
    }
    @GetMapping("/all")
    public ResponseEntity<List<User>> getAllUsers() {

        return ResponseEntity.ok(userService.getAllUsers());
    }

    @PutMapping("/{id}")
    public ResponseEntity<User> updateUser(
            @PathVariable String id,
            @RequestBody UserRequest request) {

        return ResponseEntity.ok(
                userService.updateUser(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<String> deleteUser(@PathVariable String id) {

        userService.deleteUser(id);
        return ResponseEntity.ok("User deleted successfully");
    }
}
