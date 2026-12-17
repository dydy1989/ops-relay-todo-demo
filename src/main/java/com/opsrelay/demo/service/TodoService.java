package com.opsrelay.demo.service;

import com.opsrelay.demo.model.Todo;
import com.opsrelay.demo.repository.TodoRepository;

import java.util.List;
import java.util.Optional;

public class TodoService {
    public static final int MAX_TITLE_LENGTH = 50;

    private final TodoRepository repository;

    public TodoService(TodoRepository repository) {
        this.repository = repository;
    }

    public List<Todo> listTodos() {
        return repository.findAll();
    }

    public Optional<Todo> getTodo(long id) {
        return repository.findById(id);
    }

    public Todo createTodo(String rawTitle) {
        String title = validateTitle(rawTitle);
        return repository.create(title);
    }

    public Optional<Todo> updateTodo(long id, String rawTitle, Boolean completed) {
        String title = null;
        if (rawTitle != null) {
            title = validateTitle(rawTitle);
        }
        if (title == null && completed == null) {
            throw new IllegalArgumentException("At least one of 'title' or 'completed' must be provided");
        }
        return repository.update(id, title, completed);
    }

    public Optional<Todo> toggleTodo(long id) {
        return repository.toggleCompleted(id);
    }

    public boolean deleteTodo(long id) {
        return repository.delete(id);
    }

    public int deleteCompleted() {
        return repository.deleteCompleted();
    }

    private String validateTitle(String rawTitle) {
        if (rawTitle == null) {
            throw new IllegalArgumentException("标题不能为空");
        }
        String trimmed = rawTitle.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("标题不能为空");
        }
        if (trimmed.length() > MAX_TITLE_LENGTH) {
            throw new IllegalArgumentException("标题长度不能超过 " + MAX_TITLE_LENGTH + " 个字符");
        }
        return trimmed;
    }
}
