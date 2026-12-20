package com.campusresolve.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * CampusResolve shared multi-user REST API (Spring Boot 3 + PostgreSQL + Flyway).
 */
@SpringBootApplication
public class CampusResolveApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(CampusResolveApiApplication.class, args);
    }
}
