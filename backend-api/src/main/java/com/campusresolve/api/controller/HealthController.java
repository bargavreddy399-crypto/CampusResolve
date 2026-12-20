package com.campusresolve.api.controller;

import com.campusresolve.api.service.PhotoStorageService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final PhotoStorageService photoStorageService;

    public HealthController(PhotoStorageService photoStorageService) {
        this.photoStorageService = photoStorageService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "ok", true,
                "service", "campus-resolve-api",
                "storage", photoStorageService.getStatus()
        );
    }
}
