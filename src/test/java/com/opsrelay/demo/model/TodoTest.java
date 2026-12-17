package com.opsrelay.demo.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TodoTest {
    @Test
    public void testDefaultAndExplicitPriority() {
        Todo defaults = new Todo();
        assertEquals(Todo.PRIORITY_MEDIUM, defaults.getPriority());

        Todo legacyConstructor = new Todo(1L, "Legacy", false, "2024-01-01T00:00:00Z");
        assertEquals(Todo.PRIORITY_MEDIUM, legacyConstructor.getPriority());

        Todo explicit = new Todo(2L, "Urgent", false, Todo.PRIORITY_HIGH, "2024-01-01T00:00:00Z");
        assertEquals(Todo.PRIORITY_HIGH, explicit.getPriority());
    }

    @Test
    public void testPriorityValidation() {
        assertTrue(Todo.isValidPriority("high"));
        assertTrue(Todo.isValidPriority("medium"));
        assertTrue(Todo.isValidPriority("low"));
        assertFalse(Todo.isValidPriority(null));
        assertFalse(Todo.isValidPriority("HIGH"));
        assertFalse(Todo.isValidPriority("urgent"));
        assertFalse(Todo.isValidPriority(""));
    }
}
