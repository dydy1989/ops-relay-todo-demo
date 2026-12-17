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
import static org.junit.Assert.assertTrue;

public class TodoRepositoryPriorityTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void testPriorityDefaultsOrderingAndPersistence() throws Exception {
        File dbFile = new File(temporaryFolder.newFolder("prioritydb"), "todos.db");
        DatabaseManager db = new DatabaseManager(dbFile.getAbsolutePath());
        db.initialize();
        TodoRepository repository = new TodoRepository(db);

        Todo low = repository.create("Low task", Todo.PRIORITY_LOW);
        Todo highFirst = repository.create("High first", Todo.PRIORITY_HIGH);
        Todo medium = repository.create("Medium task");
        Todo highSecond = repository.create("High second", Todo.PRIORITY_HIGH);
        Todo lowSecond = repository.create("Low second", Todo.PRIORITY_LOW);

        assertEquals(Todo.PRIORITY_MEDIUM, medium.getPriority());

        List<Todo> ordered = repository.findAll();
        assertEquals(5, ordered.size());
        assertEquals(highSecond.getId(), ordered.get(0).getId());
        assertEquals(highFirst.getId(), ordered.get(1).getId());
        assertEquals(medium.getId(), ordered.get(2).getId());
        assertEquals(lowSecond.getId(), ordered.get(3).getId());
        assertEquals(low.getId(), ordered.get(4).getId());

        // Update priority while preserving title/completed.
        Optional<Todo> promoted = repository.update(low.getId(), null, null, Todo.PRIORITY_HIGH);
        assertTrue(promoted.isPresent());
        assertEquals(Todo.PRIORITY_HIGH, promoted.get().getPriority());
        assertEquals("Low task", promoted.get().getTitle());

        // Toggle must preserve priority.
        Optional<Todo> toggled = repository.toggleCompleted(highFirst.getId());
        assertTrue(toggled.isPresent());
        assertTrue(toggled.get().isCompleted());
        assertEquals(Todo.PRIORITY_HIGH, toggled.get().getPriority());

        // Reopen database and verify persisted priority.
        DatabaseManager reopenedDb = new DatabaseManager(dbFile.getAbsolutePath());
        reopenedDb.initialize();
        TodoRepository reopened = new TodoRepository(reopenedDb);
        assertEquals(Todo.PRIORITY_HIGH, reopened.findById(low.getId()).get().getPriority());
        assertEquals(highFirst.getId(), reopened.findById(highFirst.getId()).get().getId());
        assertEquals(Todo.PRIORITY_HIGH, reopened.findById(highFirst.getId()).get().getPriority());
    }
}
