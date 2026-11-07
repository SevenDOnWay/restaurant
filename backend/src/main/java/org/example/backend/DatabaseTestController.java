package org.example.backend;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/test")
public class DatabaseTestController {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseTestController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/db")
    public ResponseEntity<Map<String, Object>> testDatabaseConnection() {
        Map<String, Object> response = new HashMap<>();
        try {
            String version = jdbcTemplate.queryForObject("SELECT version()", String.class);
            String currentDb = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
            String currentTime = jdbcTemplate.queryForObject("SELECT TO_CHAR(now(), 'YYYY-MM-DD HH24:MI:SS OF')", String.class);

            response.put("status", "SUCCESS");
            response.put("message", "Connected successfully to Neon PostgreSQL!");
            response.put("database", currentDb);
            response.put("serverTime", currentTime);
            response.put("version", version);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("status", "ERROR");
            response.put("message", "Failed to connect to database: " + e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }
}
