package org.example.backend;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/test")
public class DatabaseTestController {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseTestController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Quick health check / connection test
     * GET http://localhost:8080/api/test/db
     */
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

    /**
     * Run custom SQL queries from Postman for testing
     * POST http://localhost:8080/api/test/query
     * Body: { "query": "SELECT NOW();" }
     */
    @PostMapping("/query")
    public ResponseEntity<Map<String, Object>> executeCustomQuery(@RequestBody Map<String, String> request) {
        Map<String, Object> response = new HashMap<>();
        String sql = request.get("query");

        if (sql == null || sql.trim().isEmpty()) {
            response.put("status", "ERROR");
            response.put("message", "Request body must contain 'query' field, e.g. { \"query\": \"SELECT current_database();\" }");
            return ResponseEntity.badRequest().body(response);
        }

        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql);
            response.put("status", "SUCCESS");
            response.put("count", rows.size());
            response.put("data", rows);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            response.put("status", "ERROR");
            response.put("message", "Query execution failed: " + e.getMessage());
            return ResponseEntity.badRequest().body(response);
        }
    }
}
