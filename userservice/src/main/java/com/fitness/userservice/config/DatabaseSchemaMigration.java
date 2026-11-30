package com.fitness.userservice.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

@Component
@RequiredArgsConstructor
@Slf4j
public class DatabaseSchemaMigration {

    private final DataSource dataSource;

    @PostConstruct
    public void migrateSchema() {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {

            log.info("Running automatic database schema migration for users table...");

            // 1. Add auth_provider column if it does not exist
            statement.execute(
                    "ALTER TABLE users ADD COLUMN IF NOT EXISTS auth_provider VARCHAR(50) DEFAULT 'LOCAL';"
            );

            // 2. Set default value for any existing null rows
            statement.execute(
                    "UPDATE users SET auth_provider = 'LOCAL' WHERE auth_provider IS NULL;"
            );

            // 3. Make password nullable for Google OAuth users
            statement.execute(
                    "ALTER TABLE users ALTER COLUMN password DROP NOT NULL;"
            );

            log.info("Database schema migration completed successfully.");
        } catch (Exception e) {
            log.warn("Database schema migration note (will be handled by Hibernate if table not yet created): {}", e.getMessage());
        }
    }
}
