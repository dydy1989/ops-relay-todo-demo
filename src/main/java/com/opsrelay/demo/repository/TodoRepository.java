package com.opsrelay.demo.repository;

import com.opsrelay.demo.db.DatabaseManager;
import com.opsrelay.demo.model.Todo;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class TodoRepository {
    private static final String PRIORITY_ORDER_SQL =
            "CASE priority WHEN 'high' THEN 0 WHEN 'medium' THEN 1 WHEN 'low' THEN 2 ELSE 3 END ASC, id DESC";

    private final DatabaseManager databaseManager;

    public TodoRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public List<Todo> findAll() {
        String sql = "SELECT id, title, completed, priority, created_at FROM todos ORDER BY " + PRIORITY_ORDER_SQL;
        List<Todo> todos = new ArrayList<Todo>();
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                todos.add(mapRow(rs));
            }
            return todos;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to list todos", e);
        }
    }

    public Optional<Todo> findById(long id) {
        String sql = "SELECT id, title, completed, priority, created_at FROM todos WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to find todo by id=" + id, e);
        }
    }

    public Todo create(String title) {
        return create(title, Todo.PRIORITY_MEDIUM);
    }

    public Todo create(String title, String priority) {
        String nextPriority = priority == null ? Todo.PRIORITY_MEDIUM : validatePriority(priority);
        String createdAt = Instant.now().toString();
        String sql = "INSERT INTO todos (title, completed, priority, created_at) VALUES (?, 0, ?, ?)";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, title);
            ps.setString(2, nextPriority);
            ps.setString(3, createdAt);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    long id = keys.getLong(1);
                    return new Todo(id, title, false, nextPriority, createdAt);
                }
            }
            throw new RuntimeException("Failed to retrieve generated id for new todo");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create todo", e);
        }
    }

    public Optional<Todo> update(long id, String title, Boolean completed) {
        return update(id, title, completed, null);
    }

    public Optional<Todo> update(long id, String title, Boolean completed, String priority) {
        Optional<Todo> existingOpt = findById(id);
        if (!existingOpt.isPresent()) {
            return Optional.empty();
        }
        Todo existing = existingOpt.get();
        String nextTitle = title != null ? title : existing.getTitle();
        boolean nextCompleted = completed != null ? completed.booleanValue() : existing.isCompleted();
        String nextPriority = priority != null ? validatePriority(priority) : normalizePriority(existing.getPriority());

        String sql = "UPDATE todos SET title = ?, completed = ?, priority = ? WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nextTitle);
            ps.setInt(2, nextCompleted ? 1 : 0);
            ps.setString(3, nextPriority);
            ps.setLong(4, id);
            ps.executeUpdate();
            return Optional.of(new Todo(id, nextTitle, nextCompleted, nextPriority, existing.getCreatedAt()));
        } catch (SQLException e) {
            throw new RuntimeException("Failed to update todo id=" + id, e);
        }
    }

    public Optional<Todo> toggleCompleted(long id) {
        Optional<Todo> existingOpt = findById(id);
        if (!existingOpt.isPresent()) {
            return Optional.empty();
        }
        Todo existing = existingOpt.get();
        return update(id, existing.getTitle(), Boolean.valueOf(!existing.isCompleted()), existing.getPriority());
    }

    public boolean delete(long id) {
        String sql = "DELETE FROM todos WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to delete todo id=" + id, e);
        }
    }

    public int deleteCompleted() {
        String sql = "DELETE FROM todos WHERE completed = 1";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to delete completed todos", e);
        }
    }

    private Todo mapRow(ResultSet rs) throws SQLException {
        return new Todo(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getInt("completed") != 0,
                rs.getString("priority"),
                rs.getString("created_at")
        );
    }

    private String normalizePriority(String priority) {
        return (priority == null || priority.trim().isEmpty()) ? Todo.PRIORITY_MEDIUM : priority;
    }

    private String validatePriority(String priority) {
        if (!Todo.isValidPriority(priority)) {
            throw new IllegalArgumentException("Priority must be one of: high, medium, low");
        }
        return priority;
    }
}
