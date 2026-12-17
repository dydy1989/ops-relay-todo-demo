package com.opsrelay.demo.db;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {
    private static final String CREATE_TODOS_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS todos ("
            + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
            + "title TEXT NOT NULL, "
            + "completed INTEGER NOT NULL DEFAULT 0, "
            + "priority TEXT NOT NULL DEFAULT 'medium', "
            + "created_at TEXT NOT NULL"
            + ")";

    private static final String MIGRATE_PRIORITY_COLUMN_SQL =
            "ALTER TABLE todos ADD COLUMN priority TEXT NOT NULL DEFAULT 'medium'";

    private static final String NORMALIZE_PRIORITY_SQL =
            "UPDATE todos SET priority = 'medium' "
            + "WHERE priority IS NULL OR priority NOT IN ('high', 'medium', 'low')";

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
            ensurePriorityColumn(stmt);
            stmt.executeUpdate(NORMALIZE_PRIORITY_SQL);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize SQLite database: " + jdbcUrl, e);
        }
    }

    private void ensurePriorityColumn(Statement stmt) throws SQLException {
        boolean hasPriority = false;
        try (ResultSet rs = stmt.executeQuery("PRAGMA table_info(todos)")) {
            while (rs.next()) {
                if ("priority".equalsIgnoreCase(rs.getString("name"))) {
                    hasPriority = true;
                    break;
                }
            }
        }
        if (!hasPriority) {
            stmt.execute(MIGRATE_PRIORITY_COLUMN_SQL);
        }
    }

    public String getJdbcUrl() {
        return jdbcUrl;
    }
}
