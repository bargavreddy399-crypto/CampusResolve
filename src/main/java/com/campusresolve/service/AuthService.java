package com.campusresolve.service;

import com.campusresolve.model.User;
import com.campusresolve.repository.UserRepository;
import com.campusresolve.security.PasswordHasher;

import java.sql.SQLException;
import java.util.Optional;

/**
 * Handles PBKDF2 password verification and current session tracking.
 */
public class AuthService {

    private final UserRepository userRepository;
    private User currentUser;

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User authenticate(String userId, String plainPassword) throws SQLException {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("Please enter your User / Student / Employee ID.");
        }
        if (plainPassword == null || plainPassword.isEmpty()) {
            throw new IllegalArgumentException("Please enter your password.");
        }
        Optional<User> userOpt = userRepository.findById(userId.trim());
        if (userOpt.isEmpty()) {
            throw new IllegalArgumentException("Invalid User ID or password.");
        }
        User user = userOpt.get();
        if (!PasswordHasher.verify(plainPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid User ID or password.");
        }
        this.currentUser = user;
        return user;
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public void logout() {
        this.currentUser = null;
    }
}
