package com.opsrelay.demo.web;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.opsrelay.demo.db.DatabaseManager;
import com.opsrelay.demo.model.Todo;
import com.opsrelay.demo.repository.TodoRepository;
import com.opsrelay.demo.service.TodoService;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Type;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TodoServerTest {
    private static final Type TODO_LIST_TYPE = new TypeToken<List<Todo>>() {}.getType();

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private final Gson gson = new Gson();
    private File dbFile;
    private TodoServer server;
    private String baseUrl;

    @Before
    public void setUp() throws Exception {
        dbFile = new File(temporaryFolder.newFolder("webdb"), "test.db");
        startServer();
    }

    @After
    public void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    private void startServer() throws IOException {
        DatabaseManager db = new DatabaseManager(dbFile.getAbsolutePath());
        db.initialize();
        TodoRepository repository = new TodoRepository(db);
        TodoService service = new TodoService(repository);
        server = new TodoServer(service);
        server.start(0);
        baseUrl = "http://127.0.0.1:" + server.getPort();
    }

    @Test
    public void testIndexPageAndHealthEndpoint() throws Exception {
        HttpResponse index = request("GET", "/", null);
        assertEquals(200, index.status);
        assertTrue(index.body.contains("TodoList Demo"));
        assertTrue(index.body.contains("priorityInput"));
        assertTrue(index.body.contains("data-filter=\"high\""));
        assertTrue(index.body.contains("data-filter=\"medium\""));
        assertTrue(index.body.contains("data-filter=\"low\""));
        assertTrue(index.body.contains("priority-badge"));

        HttpResponse health = request("GET", "/health", null);
        assertEquals(200, health.status);
        assertTrue(health.body.contains("\"status\":\"ok\""));
    }

    @Test
    public void testTodoApiLifecycleAndValidation() throws Exception {
        // Validation error on blank title
        HttpResponse badCreate = request("POST", "/api/todos", "{\"title\":\"   \"}");
        assertEquals(400, badCreate.status);

        // Create todo
        HttpResponse createResp = request("POST", "/api/todos", "{\"title\":\"Buy milk\"}");
        assertEquals(201, createResp.status);
        Todo created = gson.fromJson(createResp.body, Todo.class);
        assertEquals("Buy milk", created.getTitle());
        assertEquals("medium", created.getPriority());
        assertFalse(created.isCompleted());

        // List todos
        HttpResponse listResp = request("GET", "/api/todos", null);
        assertEquals(200, listResp.status);
        List<Todo> todos = gson.fromJson(listResp.body, TODO_LIST_TYPE);
        assertEquals(1, todos.size());
        assertEquals(created.getId(), todos.get(0).getId());

        // Toggle todo
        HttpResponse toggleResp = request("POST", "/api/todos/" + created.getId() + "/toggle", null);
        assertEquals(200, toggleResp.status);
        Todo toggled = gson.fromJson(toggleResp.body, Todo.class);
        assertTrue(toggled.isCompleted());

        // Update todo via PUT
        HttpResponse updateResp = request("PUT", "/api/todos/" + created.getId(),
                "{\"title\":\"Buy oat milk\",\"completed\":false}");
        assertEquals(200, updateResp.status);
        Todo updated = gson.fromJson(updateResp.body, Todo.class);
        assertEquals("Buy oat milk", updated.getTitle());
        assertFalse(updated.isCompleted());

        // Restart server against same SQLite DB to verify persistence
        server.stop();
        startServer();
        HttpResponse afterRestart = request("GET", "/api/todos/" + created.getId(), null);
        assertEquals(200, afterRestart.status);
        Todo persisted = gson.fromJson(afterRestart.body, Todo.class);
        assertEquals("Buy oat milk", persisted.getTitle());
        assertFalse(persisted.isCompleted());

        // Delete todo
        HttpResponse deleteResp = request("DELETE", "/api/todos/" + created.getId(), null);
        assertEquals(200, deleteResp.status);

        // Confirm 404 after delete
        HttpResponse missing = request("GET", "/api/todos/" + created.getId(), null);
        assertEquals(404, missing.status);
    }

    @Test
    public void testPriorityApiValidationOrderingAndPartialUpdate() throws Exception {
        // Invalid priority on create is rejected.
        HttpResponse invalidCreate = request("POST", "/api/todos", "{\"title\":\"Bad\",\"priority\":\"urgent\"}");
        assertEquals(400, invalidCreate.status);

        // Missing priority remains compatible and defaults to medium.
        HttpResponse defaultResp = request("POST", "/api/todos", "{\"title\":\"Default task\"}");
        assertEquals(201, defaultResp.status);
        Todo defaultTodo = gson.fromJson(defaultResp.body, Todo.class);
        assertEquals("medium", defaultTodo.getPriority());

        HttpResponse lowResp = request("POST", "/api/todos", "{\"title\":\"Low task\",\"priority\":\"low\"}");
        assertEquals(201, lowResp.status);
        Todo lowTodo = gson.fromJson(lowResp.body, Todo.class);
        assertEquals("low", lowTodo.getPriority());

        HttpResponse highResp = request("POST", "/api/todos", "{\"title\":\"High task\",\"priority\":\"high\"}");
        assertEquals(201, highResp.status);
        Todo highTodo = gson.fromJson(highResp.body, Todo.class);
        assertEquals("high", highTodo.getPriority());

        // List is ordered high -> medium -> low.
        HttpResponse listResp = request("GET", "/api/todos", null);
        assertEquals(200, listResp.status);
        List<Todo> todos = gson.fromJson(listResp.body, TODO_LIST_TYPE);
        assertEquals(3, todos.size());
        assertEquals(highTodo.getId(), todos.get(0).getId());
        assertEquals(defaultTodo.getId(), todos.get(1).getId());
        assertEquals(lowTodo.getId(), todos.get(2).getId());

        // PATCH priority only updates priority, keeping title and completion.
        HttpResponse patchResp = request("PATCH", "/api/todos/" + defaultTodo.getId(),
                "{\"priority\":\"high\"}");
        assertEquals(200, patchResp.status);
        Todo patched = gson.fromJson(patchResp.body, Todo.class);
        assertEquals("Default task", patched.getTitle());
        assertEquals("high", patched.getPriority());
        assertFalse(patched.isCompleted());

        // Invalid priority on update is rejected and leaves data untouched.
        HttpResponse invalidUpdate = request("PUT", "/api/todos/" + highTodo.getId(),
                "{\"priority\":\"critical\"}");
        assertEquals(400, invalidUpdate.status);

        // Omitting priority on update keeps existing priority.
        HttpResponse titleUpdate = request("PUT", "/api/todos/" + highTodo.getId(),
                "{\"title\":\"High task renamed\"}");
        assertEquals(200, titleUpdate.status);
        Todo renamed = gson.fromJson(titleUpdate.body, Todo.class);
        assertEquals("High task renamed", renamed.getTitle());
        assertEquals("high", renamed.getPriority());
    }

    private HttpResponse request(String method, String path, String jsonBody) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        if (jsonBody != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            byte[] payload = jsonBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }
        }
        int status = conn.getResponseCode();
        InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        String body = stream != null ? readAll(stream) : "";
        conn.disconnect();
        return new HttpResponse(status, body);
    }

    private String readAll(InputStream is) throws IOException {
        try (InputStream in = is) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static class HttpResponse {
        final int status;
        final String body;

        HttpResponse(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }
}
