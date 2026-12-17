package com.opsrelay.demo.service;

import com.opsrelay.demo.model.Todo;
import com.opsrelay.demo.repository.TodoRepository;
import org.junit.Before;
import org.junit.Test;

import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class TodoServiceTest {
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
            lastSavedTitle = title;
            return new Todo(1L, title, false, "now");
        }

        @Override
        public Optional<Todo> update(long id, String title, Boolean completed) {
            lastSavedTitle = title;
            return Optional.of(new Todo(id, title, Boolean.TRUE.equals(completed), "now"));
        }
    }
}
