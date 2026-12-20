package com.campusresolve.api.controller;

import com.campusresolve.api.dto.ApiDtos.AuthResponse;
import com.campusresolve.api.dto.ApiDtos.LoginRequest;
import com.campusresolve.api.dto.ApiDtos.RegisterStudentRequest;
import com.campusresolve.api.dto.ApiDtos.UserDto;
import com.campusresolve.api.model.UserEntity;
import com.campusresolve.api.model.UserRole;
import com.campusresolve.api.repo.UserJpaRepository;
import com.campusresolve.api.security.JwtService;
import com.campusresolve.api.security.PasswordHasher;
import com.campusresolve.api.security.UserPrincipal;
import com.campusresolve.api.service.SlaService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthController {

    private static final java.util.Set<String> KNOWN_DEMO_PASSWORDS = java.util.Set.of(
            "Student@123", "Faculty@123", "Admin@123", "Staff@123", "password", "12345678"
    );

    private final UserJpaRepository userRepo;
    private final JwtService jwtService;
    private final boolean blockDemoLogin;

    public AuthController(
            UserJpaRepository userRepo,
            JwtService jwtService,
            @Value("${campusresolve.security.block-demo-login:false}") boolean blockDemoLogin
    ) {
        this.userRepo = userRepo;
        this.jwtService = jwtService;
        this.blockDemoLogin = blockDemoLogin;
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest req) {
        var opt = userRepo.findByUserIdIgnoreCase(req.userId().trim());
        if (opt.isEmpty() || !PasswordHasher.verify(req.password(), opt.get().getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid User ID or password."));
        }
        UserEntity user = opt.get();
        if (blockDemoLogin && user.isDemo()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Synthetic demo accounts are disabled in production."));
        }
        String token = jwtService.issueToken(user);
        return ResponseEntity.ok(new AuthResponse(token, toDto(user)));
    }

    @PostMapping("/auth/register")
    public ResponseEntity<?> registerStudent(@Valid @RequestBody RegisterStudentRequest req) {
        if (KNOWN_DEMO_PASSWORDS.contains(req.password())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Please choose a strong unique password (known demo/weak passwords are not allowed)."));
        }
        String uid = req.userId().trim().toUpperCase();
        if (userRepo.findByUserIdIgnoreCase(uid).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "User ID already exists: " + uid));
        }
        // Self-registration strictly creates STUDENT_FACULTY accounts only (never ADMIN/STAFF).
        UserEntity entity = new UserEntity();
        entity.setUserId(uid);
        entity.setFullName(req.fullName().trim());
        entity.setRole(UserRole.STUDENT_FACULTY);
        entity.setDepartment(req.department().trim());
        entity.setPasswordHash(PasswordHasher.hash(req.password()));
        entity.setDemo(false);
        entity.setCreatedAt(LocalDateTime.now().format(SlaService.ISO_FMT));
        userRepo.save(entity);

        String token = jwtService.issueToken(entity);
        return ResponseEntity.status(HttpStatus.CREATED).body(new AuthResponse(token, toDto(entity)));
    }

    @GetMapping("/auth/me")
    public UserDto me(@AuthenticationPrincipal UserPrincipal principal) {
        return userRepo.findById(principal.userId())
                .map(this::toDto)
                .orElse(new UserDto(principal.userId(), principal.fullName(), principal.role().name(), principal.department(), false));
    }

    @GetMapping("/users/staff")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserDto> listMaintenanceStaff() {
        return userRepo.findByRoleOrderByFullNameAsc(UserRole.MAINTENANCE_STAFF).stream()
                .map(this::toDto)
                .toList();
    }

    private UserDto toDto(UserEntity u) {
        return new UserDto(u.getUserId(), u.getFullName(), u.getRole().name(), u.getDepartment(), u.isDemo());
    }
}
