package com.opsrelay.demo.service;

import com.opsrelay.demo.db.DatabaseManager;
import com.opsrelay.demo.model.Todo;
import com.opsrelay.demo.repository.TodoRepository;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class TodoServiceTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private TodoService service;

    @Before
    public void setUp() throws Exception {
        File dbFile = new File(temporaryFolder.newFolder("servicedb"), "todo.db");
        DatabaseManager db = new DatabaseManager(dbFile.getAbsolutePath());
        db.initialize();
        service = new TodoService(new TodoRepository(db));
    }

    @Test
    public void testCreateDefaultsToMediumAndAcceptsValidPriorities() {
        Todo defaultTodo = service.createTodo("Default priority");
        assertEquals(Todo.PRIORITY_MEDIUM, defaultTodo.getPriority());

        Todo highTodo = service.createTodo("High priority", Todo.PRIORITY_HIGH);
        assertEquals(Todo.PRIORITY_HIGH, highTodo.getPriority());

        Todo lowTodo = service.createTodo("Low priority", Todo.PRIORITY_LOW);
        assertEquals(Todo.PRIORITY_LOW, lowTodo.getPriority());
    }

    @Test
    public void testRejectsInvalidPriorityOnCreateAndUpdate() {
        try {
            service.createTodo("Invalid", "urgent");
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Priority"));
        }

        Todo created = service.createTodo("Task", Todo.PRIORITY_HIGH);
        try {
            service.updateTodo(created.getId(), null, null, "");
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Priority"));
        }
    }

    @Test
    public void testUpdatePriorityOnlyKeepsOtherFields() {
        Todo created = service.createTodo("Keep title", Todo.PRIORITY_LOW);
        Optional<Todo> updated = service.updateTodo(created.getId(), null, null, Todo.PRIORITY_HIGH);
        assertTrue(updated.isPresent());
        assertEquals("Keep title", updated.get().getTitle());
        assertFalse(updated.get().isCompleted());
        assertEquals(Todo.PRIORITY_HIGH, updated.get().getPriority());

        // Omitting priority preserves the existing value.
        Optional<Todo> completed = service.updateTodo(created.getId(), null, Boolean.TRUE);
        assertTrue(completed.isPresent());
        assertEquals(Todo.PRIORITY_HIGH, completed.get().getPriority());
        assertTrue(completed.get().isCompleted());
    }
}
