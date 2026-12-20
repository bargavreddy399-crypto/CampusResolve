package com.campusresolve.api.security;

import com.campusresolve.api.model.UserEntity;
import com.campusresolve.api.model.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Optional;

@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private final SecretKey signingKey;
    private final long expirationMinutes;

    public JwtService(
            @Value("${campusresolve.jwt.secret:}") String configuredSecret,
            @Value("${campusresolve.jwt.expiration-minutes:480}") long expirationMinutes,
            @Value("${campusresolve.security.require-strong-jwt-secret:false}") boolean requireStrongSecret) {
        this.expirationMinutes = Math.max(1, expirationMinutes);
        String trimmed = configuredSecret == null ? "" : configuredSecret.trim();
        boolean isWeak = trimmed.length() < 32
                || trimmed.toLowerCase().contains("change-me")
                || trimmed.toLowerCase().contains("local-docker-dev");

        if (!isWeak) {
            this.signingKey = Keys.hmacShaKeyFor(trimmed.getBytes(StandardCharsets.UTF_8));
        } else if (requireStrongSecret) {
            throw new IllegalStateException(
                    "CAMPUSRESOLVE_JWT_SECRET must be set to a strong secret (>= 32 random chars) in production.");
        } else {
            byte[] randomBytes = new byte[48];
            new SecureRandom().nextBytes(randomBytes);
            this.signingKey = Keys.hmacShaKeyFor(randomBytes);
            log.warn("CAMPUSRESOLVE_JWT_SECRET not set or < 32 chars; generated ephemeral random key for dev session.");
        }
    }

    public String issueToken(UserEntity user) {
        Instant now = Instant.now();
        Instant exp = now.plus(expirationMinutes, ChronoUnit.MINUTES);
        return Jwts.builder()
                .subject(user.getUserId())
                .claim("name", user.getFullName())
                .claim("role", user.getRole().name())
                .claim("dept", user.getDepartment())
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(signingKey)
                .compact();
    }

    public Optional<UserPrincipal> parseToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String userId = claims.getSubject();
            String name = claims.get("name", String.class);
            String roleStr = claims.get("role", String.class);
            String dept = claims.get("dept", String.class);
            if (userId == null || roleStr == null) {
                return Optional.empty();
            }
            return Optional.of(new UserPrincipal(userId, name == null ? userId : name, UserRole.valueOf(roleStr),
                    dept == null ? "" : dept));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
