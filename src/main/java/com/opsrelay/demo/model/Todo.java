package com.opsrelay.demo.model;

public class Todo {
    public static final String PRIORITY_HIGH = "high";
    public static final String PRIORITY_MEDIUM = "medium";
    public static final String PRIORITY_LOW = "low";

    private long id;
    private String title;
    private boolean completed;
    private String priority = PRIORITY_MEDIUM;
    private String createdAt;

    public Todo() {
    }

    public Todo(long id, String title, boolean completed, String createdAt) {
        this(id, title, completed, PRIORITY_MEDIUM, createdAt);
    }

    public Todo(long id, String title, boolean completed, String priority, String createdAt) {
        this.id = id;
        this.title = title;
        this.completed = completed;
        this.priority = (priority == null || priority.trim().isEmpty()) ? PRIORITY_MEDIUM : priority;
        this.createdAt = createdAt;
    }

    public static boolean isValidPriority(String priority) {
        return PRIORITY_HIGH.equals(priority)
                || PRIORITY_MEDIUM.equals(priority)
                || PRIORITY_LOW.equals(priority);
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = (priority == null || priority.trim().isEmpty()) ? PRIORITY_MEDIUM : priority;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
