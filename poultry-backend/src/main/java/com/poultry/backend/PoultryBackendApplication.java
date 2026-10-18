package com.poultry.backend;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;

@Slf4j
@SpringBootApplication
@EnableScheduling
public class PoultryBackendApplication {

    public static void main(String[] args) {
        loadDotenv();
        SpringApplication.run(PoultryBackendApplication.class, args);
    }

    /**
     * Reads .env file from working directory, parent directory, or module directory,
     * ensuring variables like GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET are loaded.
     */
    private static void loadDotenv() {
        String userDir = System.getProperty("user.dir", ".");
        String[] possiblePaths = {
            ".env",
            "../.env",
            userDir + "/.env",
            userDir + "/poultry-backend/.env",
            userDir + "/../.env"
        };

        for (String path : possiblePaths) {
            File envFile = new File(path);
            if (envFile.exists() && envFile.isFile()) {
                try (BufferedReader reader = new BufferedReader(new FileReader(envFile))) {
                    log.info("Loading environment variables from: {}", envFile.getCanonicalPath());
                    String line;
                    while ((line = reader.readLine()) != null) {
                        line = line.trim();
                        if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) {
                            continue;
                        }
                        int idx = line.indexOf('=');
                        String key = line.substring(0, idx).trim();
                        String val = line.substring(idx + 1).trim();

                        if ((val.startsWith("\"") && val.endsWith("\"")) || (val.startsWith("'") && val.endsWith("'"))) {
                            val = val.substring(1, val.length() - 1);
                        }

                        // Set into System properties if non-empty and not already set in OS environment
                        if (!val.isBlank() && System.getProperty(key) == null && System.getenv(key) == null) {
                            System.setProperty(key, val);
                        }
                    }
                    break;
                } catch (Exception e) {
                    log.warn("Failed to parse .env file at {}: {}", path, e.getMessage());
                }
            }
        }
    }
}
