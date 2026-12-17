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
import java.net.Socket;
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

        HttpResponse health = request("GET", "/health", null);
        assertEquals(200, health.status);
        assertTrue(health.body.contains("\"status\":\"ok\""));
    }

    @Test
    public void testTodoApiLifecycleAndValidation() throws Exception {
        // Validation error on blank title (Chinese message)
        HttpResponse badCreate = request("POST", "/api/todos", "{\"title\":\"   \"}");
        assertEquals(400, badCreate.status);
        assertTrue(badCreate.body.contains("error"));
        assertTrue(badCreate.body.contains("标题不能为空"));

        // Validation error when title exceeds 50 characters after trim
        String overLimit = repeat("a", 51);
        HttpResponse tooLongCreate = request("POST", "/api/todos", "{\"title\":\"  " + overLimit + "  \"}");
        assertEquals(400, tooLongCreate.status);
        assertTrue(tooLongCreate.body.contains("50"));
        assertTrue(tooLongCreate.body.contains("标题长度不能超过"));

        // Exact 50-character boundary is accepted and stored trimmed
        String exactLimit = repeat("b", 50);
        HttpResponse boundaryCreate = request("POST", "/api/todos", "{\"title\":\"  " + exactLimit + "  \"}");
        assertEquals(201, boundaryCreate.status);
        Todo boundaryTodo = gson.fromJson(boundaryCreate.body, Todo.class);
        assertEquals(exactLimit, boundaryTodo.getTitle());
        HttpResponse boundaryDelete = request("DELETE", "/api/todos/" + boundaryTodo.getId(), null);
        assertEquals(200, boundaryDelete.status);

        // Create todo (title is trimmed before saving)
        HttpResponse createResp = request("POST", "/api/todos", "{\"title\":\"  Buy milk  \"}");
        assertEquals(201, createResp.status);
        Todo created = gson.fromJson(createResp.body, Todo.class);
        assertEquals("Buy milk", created.getTitle());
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

        // Validation error on update with blank or overlong title
        HttpResponse badUpdateBlank = request("PUT", "/api/todos/" + created.getId(),
                "{\"title\":\"   \"}");
        assertEquals(400, badUpdateBlank.status);
        assertTrue(badUpdateBlank.body.contains("标题不能为空"));

        HttpResponse badUpdateLong = request("PUT", "/api/todos/" + created.getId(),
                "{\"title\":\"" + overLimit + "\"}");
        assertEquals(400, badUpdateLong.status);
        assertTrue(badUpdateLong.body.contains("50"));
        assertTrue(badUpdateLong.body.contains("标题长度不能超过"));

        // Update todo via PUT
        HttpResponse updateResp = request("PUT", "/api/todos/" + created.getId(),
                "{\"title\":\"  Buy oat milk  \",\"completed\":false}");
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
    public void testEditPreservesStateAndClearCompletedEndpoint() throws Exception {
        Todo active = createTodo("Active item");
        Todo completed = createTodo("Completed item");
        Todo toggled = gson.fromJson(
                request("POST", "/api/todos/" + completed.getId() + "/toggle", null).body,
                Todo.class);
        assertTrue(toggled.isCompleted());
        String originalCreatedAt = toggled.getCreatedAt();

        // PATCH editing just the title keeps completed flag and createdAt
        HttpResponse patchResp = request("PATCH", "/api/todos/" + completed.getId(),
                "{\"title\":\"  Renamed item  \"}");
        assertEquals(200, patchResp.status);
        Todo patched = gson.fromJson(patchResp.body, Todo.class);
        assertEquals("Renamed item", patched.getTitle());
        assertTrue(patched.isCompleted());
        assertEquals(originalCreatedAt, patched.getCreatedAt());

        // Cancel-before-confirm behavior: nothing is removed until DELETE is sent
        HttpResponse listBeforeClear = request("GET", "/api/todos", null);
        List<Todo> beforeClear = gson.fromJson(listBeforeClear.body, TODO_LIST_TYPE);
        assertEquals(2, beforeClear.size());

        // Clear completed removes only completed todos
        HttpResponse clearResp = request("DELETE", "/api/todos/completed", null);
        assertEquals(200, clearResp.status);
        assertTrue(clearResp.body.contains("\"deleted\":1"));

        HttpResponse listAfterClear = request("GET", "/api/todos", null);
        List<Todo> afterClear = gson.fromJson(listAfterClear.body, TODO_LIST_TYPE);
        assertEquals(1, afterClear.size());
        assertEquals(active.getId(), afterClear.get(0).getId());
        assertFalse(afterClear.get(0).isCompleted());

        // Clearing again with no completed todos is a safe no-op
        HttpResponse clearAgain = request("DELETE", "/api/todos/completed", null);
        assertEquals(200, clearAgain.status);
        assertTrue(clearAgain.body.contains("\"deleted\":0"));

        // Unsupported method on bulk endpoint
        HttpResponse wrongMethod = request("GET", "/api/todos/completed", null);
        assertEquals(405, wrongMethod.status);
    }

    private Todo createTodo(String title) throws IOException {
        HttpResponse response = request("POST", "/api/todos", "{\"title\":\"" + title + "\"}");
        assertEquals(201, response.status);
        return gson.fromJson(response.body, Todo.class);
    }

    private HttpResponse request(String method, String path, String jsonBody) throws IOException {
        if ("PATCH".equals(method)) {
            // HttpURLConnection rejects PATCH on JDK 8, so send it over a raw socket.
            return requestWithRawPatch(path, jsonBody);
        }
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

    private HttpResponse requestWithRawPatch(String path, String jsonBody) throws IOException {
        byte[] bodyBytes = jsonBody == null
                ? new byte[0]
                : jsonBody.getBytes(StandardCharsets.UTF_8);
        String headers = "PATCH " + path + " HTTP/1.1\r\n"
                + "Host: 127.0.0.1:" + server.getPort() + "\r\n"
                + "Content-Type: application/json; charset=UTF-8\r\n"
                + "Content-Length: " + bodyBytes.length + "\r\n"
                + "Connection: close\r\n\r\n";
        try (Socket socket = new Socket("127.0.0.1", server.getPort())) {
            socket.setSoTimeout(5000);
            OutputStream os = socket.getOutputStream();
            os.write(headers.getBytes(StandardCharsets.US_ASCII));
            os.write(bodyBytes);
            os.flush();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            InputStream in = socket.getInputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            byte[] raw = out.toByteArray();
            int headerEnd = -1;
            for (int i = 0; i + 3 < raw.length; i++) {
                if (raw[i] == '\r' && raw[i + 1] == '\n'
                        && raw[i + 2] == '\r' && raw[i + 3] == '\n') {
                    headerEnd = i;
                    break;
                }
            }
            if (headerEnd < 0) {
                throw new IOException("Malformed HTTP response");
            }
            String head = new String(raw, 0, headerEnd, StandardCharsets.US_ASCII);
            String statusLine = head.split("\r\n", 2)[0];
            String[] statusParts = statusLine.split(" ");
            int status = Integer.parseInt(statusParts[1]);
            String body = new String(raw, headerEnd + 4, raw.length - headerEnd - 4,
                    StandardCharsets.UTF_8);
            return new HttpResponse(status, body);
        }
    }

    private String repeat(String value, int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.append(value);
        }
        return sb.toString();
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
