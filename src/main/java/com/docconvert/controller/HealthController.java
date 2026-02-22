package com.docconvert.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/health")
@RequiredArgsConstructor
@Tag(name = "Health", description = "Health check endpoints")
public class HealthController {

    @GetMapping
    @Operation(summary = "Health check", description = "Returns service health status")
    public ResponseEntity<Map<String, Object>> healthCheck() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "timestamp", LocalDateTime.now().toString(),
                "service", "DocConvert API",
                "version", "2.0.0"
        ));
    }

    @GetMapping("/ready")
    @Operation(summary = "Readiness check", description = "Returns service readiness status")
    public ResponseEntity<Map<String, Object>> readinessCheck() {
        return ResponseEntity.ok(Map.of(
                "status", "READY",
                "timestamp", LocalDateTime.now().toString()
        ));
    }

    @GetMapping("/live")
    @Operation(summary = "Liveness check", description = "Returns service liveness status")
    public ResponseEntity<Map<String, Object>> livenessCheck() {
        return ResponseEntity.ok(Map.of(
                "status", "LIVE",
                "timestamp", LocalDateTime.now().toString()
        ));
    }
}