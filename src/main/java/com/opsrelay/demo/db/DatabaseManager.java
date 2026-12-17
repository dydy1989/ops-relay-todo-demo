package com.opsrelay.demo.db;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {
    private static final String CREATE_TODOS_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS todos ("
            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
            + "title TEXT NOT NULL, "
            + "completed INTEGER NOT NULL DEFAULT 0, "
            + "created_at TEXT NOT NULL"
            + ")";

    private final String jdbcUrl;

    public DatabaseManager(String dbFilePath) {
        if (dbFilePath == null || dbFilePath.trim().isEmpty()) {
            throw new IllegalArgumentException("Database file path must not be empty");
        }
        String normalized = dbFilePath.trim();
        if (!":memory:".equals(normalized)) {
            File dbFile = new File(normalized);
            File parent = dbFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
                throw new IllegalStateException("Failed to create database directory: " + parent.getAbsolutePath());
            }
        }
        this.jdbcUrl = "jdbc:sqlite:" + normalized;
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    public void initialize() {
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(CREATE_TODOS_TABLE_SQL);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize SQLite database: " + jdbcUrl, e);
        }
    }

    public String getJdbcUrl() {
        return jdbcUrl;
    }
}
