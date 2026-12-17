package com.opsrelay.demo.repository;

import com.opsrelay.demo.db.DatabaseManager;
import com.opsrelay.demo.model.Todo;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.List;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class TodoRepositoryTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void testCrudAndPersistenceAcrossInstances() throws Exception {
        File dbFile = new File(temporaryFolder.newFolder("db"), "todos.db");
        DatabaseManager db1 = new DatabaseManager(dbFile.getAbsolutePath());
        db1.initialize();
        TodoRepository repo1 = new TodoRepository(db1);

        assertTrue(repo1.findAll().isEmpty());

        Todo first = repo1.create("Write JDK 8 demo");
        Todo second = repo1.create("Verify SQLite persistence");
        assertTrue(first.getId() > 0);
        assertTrue(second.getId() > first.getId());
        assertFalse(first.isCompleted());
        assertNotNull(first.getCreatedAt());

        List<Todo> list = repo1.findAll();
        assertEquals(2, list.size());
        assertEquals(second.getId(), list.get(0).getId());
        assertEquals(first.getId(), list.get(1).getId());

        Optional<Todo> toggled = repo1.toggleCompleted(first.getId());
        assertTrue(toggled.isPresent());
        assertTrue(toggled.get().isCompleted());

        Optional<Todo> updated = repo1.update(second.getId(), "Verify SQLite persistence (updated)", Boolean.TRUE);
        assertTrue(updated.isPresent());
        assertEquals("Verify SQLite persistence (updated)", updated.get().getTitle());
        assertTrue(updated.get().isCompleted());

        // Re-open SQLite file from a brand new DatabaseManager + TodoRepository instance
        DatabaseManager db2 = new DatabaseManager(dbFile.getAbsolutePath());
        db2.initialize();
        TodoRepository repo2 = new TodoRepository(db2);

        Optional<Todo> persistedFirst = repo2.findById(first.getId());
        assertTrue(persistedFirst.isPresent());
        assertEquals("Write JDK 8 demo", persistedFirst.get().getTitle());
        assertTrue(persistedFirst.get().isCompleted());

        assertTrue(repo2.delete(first.getId()));
        assertFalse(repo2.delete(first.getId()));
        assertFalse(repo2.findById(first.getId()).isPresent());
        assertEquals(1, repo2.findAll().size());
    }
}
