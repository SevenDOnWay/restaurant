package org.example.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@SpringBootApplication
@EnableScheduling
public class BackendApplication {

    static {
        loadDotenv();
    }

    public static void main(String[] args) {
        loadDotenv();
        SpringApplication.run(BackendApplication.class, args);
    }

    public static void loadDotenv() {
        String userDir = System.getProperty("user.dir", ".");
        List<Path> candidatePaths = List.of(
                Paths.get(".env"),
                Paths.get("..", ".env"),
                Paths.get(userDir, ".env"),
                Paths.get(userDir, "..", ".env")
        );

        for (Path path : candidatePaths) {
            Path abs = path.toAbsolutePath().normalize();
            if (Files.isRegularFile(abs)) {
                try (var lines = Files.lines(abs)) {
                    lines.map(String::trim)
                            .filter(line -> !line.isEmpty() && !line.startsWith("#") && line.contains("="))
                            .forEach(line -> {
                                int idx = line.indexOf('=');
                                String key = line.substring(0, idx).trim();
                                String val = line.substring(idx + 1).trim();
                                if ((val.startsWith("\"") && val.endsWith("\"")) || (val.startsWith("'") && val.endsWith("'"))) {
                                    val = val.substring(1, val.length() - 1);
                                }
                                if (System.getProperty(key) == null || System.getProperty(key).isBlank()) {
                                    System.setProperty(key, val);
                                }
                            });
                    break;
                } catch (Exception ignored) {
                }
            }
        }
    }
}
