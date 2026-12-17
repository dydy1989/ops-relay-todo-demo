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
    private RecordingRepository repository;

    @Before
    public void setUp() {
        repository = new RecordingRepository();
        service = new TodoService(repository);
    }

    @Test
    public void testCreateRejectsBlankTitle() {
        assertBlankTitleRejected(null);
        assertBlankTitleRejected("");
        assertBlankTitleRejected("   \t\n ");
    }

    @Test
    public void testCreateAcceptsTrimmedTitleAtBoundary() {
        String exactLimit = repeat("a", 50);
        Todo created = service.createTodo("  " + exactLimit + "  ");
        assertEquals(exactLimit, created.getTitle());
        assertEquals(exactLimit, repository.lastSavedTitle);
    }

    @Test
    public void testCreateRejectsTitleOverBoundary() {
        try {
            service.createTodo(repeat("a", 51));
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("50"));
            assertTrue(e.getMessage().contains("标题长度不能超过"));
        }
    }

    @Test
    public void testUpdateRejectsInvalidTitleAndKeepsTrimmedTitle() {
        try {
            service.updateTodo(1L, "   ", null);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("标题不能为空"));
        }

        try {
            service.updateTodo(1L, repeat("x", 51), Boolean.TRUE);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("50"));
        }

        Optional<Todo> updated = service.updateTodo(1L, "  Updated title  ", Boolean.TRUE);
        assertTrue(updated.isPresent());
        assertEquals("Updated title", updated.get().getTitle());
        assertEquals("Updated title", repository.lastSavedTitle);
    }

    @Test
    public void testDeleteCompletedDelegatesToRepository() {
        repository.completedToDelete = 3;
        assertEquals(3, service.deleteCompleted());
    }

    @Test
    public void testCreateDefaultsToMediumAndAcceptsValidPriorities() throws Exception {
        TodoService dbService = createDatabaseService();
        Todo defaultTodo = dbService.createTodo("Default priority");
        assertEquals(Todo.PRIORITY_MEDIUM, defaultTodo.getPriority());

        Todo highTodo = dbService.createTodo("High priority", Todo.PRIORITY_HIGH);
        assertEquals(Todo.PRIORITY_HIGH, highTodo.getPriority());

        Todo lowTodo = dbService.createTodo("Low priority", Todo.PRIORITY_LOW);
        assertEquals(Todo.PRIORITY_LOW, lowTodo.getPriority());
    }

    @Test
    public void testRejectsInvalidPriorityOnCreateAndUpdate() throws Exception {
        TodoService dbService = createDatabaseService();
        try {
            dbService.createTodo("Invalid", "urgent");
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Priority"));
        }

        Todo created = dbService.createTodo("Task", Todo.PRIORITY_HIGH);
        try {
            dbService.updateTodo(created.getId(), null, null, "");
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Priority"));
        }
    }

    @Test
    public void testUpdatePriorityOnlyKeepsOtherFields() throws Exception {
        TodoService dbService = createDatabaseService();
        Todo created = dbService.createTodo("Keep title", Todo.PRIORITY_LOW);
        Optional<Todo> updated = dbService.updateTodo(created.getId(), null, null, Todo.PRIORITY_HIGH);
        assertTrue(updated.isPresent());
        assertEquals("Keep title", updated.get().getTitle());
        assertFalse(updated.get().isCompleted());
        assertEquals(Todo.PRIORITY_HIGH, updated.get().getPriority());

        // Omitting priority preserves the existing value.
        Optional<Todo> completed = dbService.updateTodo(created.getId(), null, Boolean.TRUE);
        assertTrue(completed.isPresent());
        assertEquals(Todo.PRIORITY_HIGH, completed.get().getPriority());
        assertTrue(completed.get().isCompleted());
    }

    private TodoService createDatabaseService() throws Exception {
        File dbFile = new File(temporaryFolder.newFolder("servicedb"), "todo.db");
        DatabaseManager db = new DatabaseManager(dbFile.getAbsolutePath());
        db.initialize();
        return new TodoService(new TodoRepository(db));
    }

    private void assertBlankTitleRejected(String rawTitle) {
        try {
            service.createTodo(rawTitle);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("标题不能为空"));
        }
    }

    private String repeat(String value, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.append(value);
        }
        return sb.toString();
    }

    private static class RecordingRepository extends TodoRepository {
        String lastSavedTitle;
        int completedToDelete;

        RecordingRepository() {
            super(null);
        }

        @Override
        public int deleteCompleted() {
            return completedToDelete;
        }

        @Override
        public Todo create(String title) {
            return create(title, Todo.PRIORITY_MEDIUM);
        }

        @Override
        public Todo create(String title, String priority) {
            lastSavedTitle = title;
            return new Todo(1L, title, false, priority, "now");
        }

        @Override
        public Optional<Todo> update(long id, String title, Boolean completed) {
            return update(id, title, completed, null);
        }

        @Override
        public Optional<Todo> update(long id, String title, Boolean completed, String priority) {
            lastSavedTitle = title;
            return Optional.of(new Todo(id, title, Boolean.TRUE.equals(completed),
                    priority == null ? Todo.PRIORITY_MEDIUM : priority, "now"));
        }
    }
}
