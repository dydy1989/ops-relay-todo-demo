package com.opsrelay.demo.db;

import com.opsrelay.demo.model.Todo;
import com.opsrelay.demo.repository.TodoRepository;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DatabaseManagerTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void testMigratesLegacyTableWithoutPriorityColumn() throws Exception {
        File dbFile = new File(temporaryFolder.newFolder("legacy"), "todo.db");
        DatabaseManager db = new DatabaseManager(dbFile.getAbsolutePath());

        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE todos ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "title TEXT NOT NULL, "
                    + "completed INTEGER NOT NULL DEFAULT 0, "
                    + "created_at TEXT NOT NULL"
                    + ")");
            stmt.execute("INSERT INTO todos (title, completed, created_at) "
                    + "VALUES ('Legacy todo', 0, '2024-01-01T00:00:00Z')");
        }

        db.initialize();

        TodoRepository repository = new TodoRepository(db);
        Optional<Todo> migrated = repository.findById(1L);
        assertTrue(migrated.isPresent());
        assertEquals("Legacy todo", migrated.get().getTitle());
        assertEquals(Todo.PRIORITY_MEDIUM, migrated.get().getPriority());

        // New rows on the migrated table also work with priority.
        Todo created = repository.create("New high task", Todo.PRIORITY_HIGH);
        assertEquals(Todo.PRIORITY_HIGH, created.getPriority());
        assertEquals(created.getId(), repository.findAll().get(0).getId());
    }
}
