package com.opsrelay.demo;

import com.opsrelay.demo.db.DatabaseManager;
import com.opsrelay.demo.repository.TodoRepository;
import com.opsrelay.demo.service.TodoService;
import com.opsrelay.demo.web.TodoServer;

import java.io.IOException;

public class TodoApplication {
    public static final int DEFAULT_PORT = 8080;
    public static final String DEFAULT_DB_PATH = "data/todo.db";

    public static void main(String[] args) throws IOException {
        int port = parsePort(System.getenv("PORT"), DEFAULT_PORT);
        String dbPath = System.getenv("TODO_DB_PATH");
        if (dbPath == null || dbPath.trim().isEmpty()) {
            dbPath = DEFAULT_DB_PATH;
        }

        DatabaseManager databaseManager = new DatabaseManager(dbPath);
        databaseManager.initialize();

        TodoRepository repository = new TodoRepository(databaseManager);
        TodoService service = new TodoService(repository);
        final TodoServer server = new TodoServer(service);
        server.start(port);

        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                server.stop();
            }
        }));

        System.out.println("TodoList Web Server started on http://0.0.0.0:" + server.getPort()
                + " (db: " + databaseManager.getJdbcUrl() + ")");
    }

    private static int parsePort(String raw, int fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
