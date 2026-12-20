package com.campusresolve.api.security;

import com.campusresolve.api.model.UserRole;

/**
 * Authenticated principal extracted from a verified Bearer JWT.
 */
public record UserPrincipal(String userId, String fullName, UserRole role, String department) {}
