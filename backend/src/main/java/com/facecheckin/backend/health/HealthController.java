package com.facecheckin.backend.health;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final DatabaseHealthMapper database;

    public HealthController(DatabaseHealthMapper database) {
        this.database = database;
    }

    @GetMapping("/api/v1/health")
    public Map<String, String> health() {
        database.ping();
        return Map.of("status", "UP");
    }
}
