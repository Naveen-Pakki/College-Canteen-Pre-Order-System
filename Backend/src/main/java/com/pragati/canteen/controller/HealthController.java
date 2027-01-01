package com.pragati.canteen.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Health Check Controller
 * Verifies backend availability and runtime status.
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    @GetMapping({"", "/"})
    public ResponseEntity<Map<String, Object>> apiRoot() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "UP");
        response.put("application", "Pragati University Canteen Order App");
        response.put("health", "/api/health");
        response.put("login", "/api/auth/login");
        response.put("message", "Backend API is running. Most endpoints require a valid JWT Bearer token.");
        return ResponseEntity.ok(response);
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> checkHealth() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "UP");
        response.put("application", "Pragati University Canteen Order App");
        return ResponseEntity.ok(response);
    }
}

