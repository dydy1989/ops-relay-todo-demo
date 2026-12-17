package com.opsrelay.demo.web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.opsrelay.demo.model.Todo;
import com.opsrelay.demo.service.TodoService;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;

public class TodoServer {
    private final TodoService todoService;
    private final Gson gson;
    private final byte[] indexHtmlBytes;
    private HttpServer server;

    public TodoServer(TodoService todoService) {
        this.todoService = todoService;
        this.gson = new GsonBuilder().create();
        this.indexHtmlBytes = loadResource("/static/index.html");
    }

    public void start(int port) throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext("/health", new HealthHandler());
        this.server.createContext("/api/todos", new TodosApiHandler());
        this.server.createContext("/", new StaticIndexHandler());
        this.server.setExecutor(Executors.newFixedThreadPool(8));
        this.server.start();
    }

    public int getPort() {
        if (server == null) {
            throw new IllegalStateException("Server has not been started");
        }
        return server.getAddress().getPort();
    }

    public void stop() {
        if (server != null) {
            server.stop(1);
            server = null;
        }
    }

    private class HealthHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendError(exchange, 405, "Method not allowed");
                return;
            }
            sendJson(exchange, 200, Collections.singletonMap("status", "ok"));
        }
    }

    private class StaticIndexHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendError(exchange, 405, "Method not allowed");
                return;
            }
            if ("/".equals(path) || "/index.html".equals(path)) {
                Headers headers = exchange.getResponseHeaders();
                headers.set("Content-Type", "text/html; charset=UTF-8");
                exchange.sendResponseHeaders(200, indexHtmlBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(indexHtmlBytes);
                }
                return;
            }
            sendError(exchange, 404, "Not found");
        }
    }

    private class TodosApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod().toUpperCase();
            String path = exchange.getRequestURI().getPath();

            try {
                if ("/api/todos".equals(path) || "/api/todos/".equals(path)) {
                    if ("GET".equals(method)) {
                        List<Todo> todos = todoService.listTodos();
                        sendJson(exchange, 200, todos);
                        return;
                    }
                    if ("POST".equals(method)) {
                        TodoPayload payload = parsePayload(exchange);
                        Todo created = todoService.createTodo(payload.title, payload.priority);
                        sendJson(exchange, 201, created);
                        return;
                    }
                    sendError(exchange, 405, "Method not allowed");
                    return;
                }

                if (path.startsWith("/api/todos/")) {
                    String rest = path.substring("/api/todos/".length());
                    if (rest.endsWith("/")) {
                        rest = rest.substring(0, rest.length() - 1);
                    }

                    if ("completed".equals(rest)) {
                        if (!"DELETE".equals(method)) {
                            sendError(exchange, 405, "Method not allowed");
                            return;
                        }
                        int deletedCount = todoService.deleteCompleted();
                        Map<String, Object> resp = new HashMap<String, Object>();
                        resp.put("deleted", Integer.valueOf(deletedCount));
                        sendJson(exchange, 200, resp);
                        return;
                    }

                    if (rest.endsWith("/toggle")) {
                        if (!"POST".equals(method)) {
                            sendError(exchange, 405, "Method not allowed");
                            return;
                        }
                        String idPart = rest.substring(0, rest.length() - "/toggle".length());
                        long id = parseId(idPart);
                        Optional<Todo> updated = todoService.toggleTodo(id);
                        if (!updated.isPresent()) {
                            sendError(exchange, 404, "Todo not found: " + id);
                            return;
                        }
                        sendJson(exchange, 200, updated.get());
                        return;
                    }

                    long id = parseId(rest);
                    if ("GET".equals(method)) {
                        Optional<Todo> todo = todoService.getTodo(id);
                        if (!todo.isPresent()) {
                            sendError(exchange, 404, "Todo not found: " + id);
                            return;
                        }
                        sendJson(exchange, 200, todo.get());
                        return;
                    }
                    if ("PUT".equals(method) || "PATCH".equals(method)) {
                        TodoPayload payload = parsePayload(exchange);
                        Optional<Todo> updated = todoService.updateTodo(id, payload.title, payload.completed, payload.priority);
                        if (!updated.isPresent()) {
                            sendError(exchange, 404, "Todo not found: " + id);
                            return;
                        }
                        sendJson(exchange, 200, updated.get());
                        return;
                    }
                    if ("DELETE".equals(method)) {
                        boolean deleted = todoService.deleteTodo(id);
                        if (!deleted) {
                            sendError(exchange, 404, "Todo not found: " + id);
                            return;
                        }
                        Map<String, Object> resp = new HashMap<String, Object>();
                        resp.put("deleted", Boolean.TRUE);
                        resp.put("id", Long.valueOf(id));
                        sendJson(exchange, 200, resp);
                        return;
                    }
                    sendError(exchange, 405, "Method not allowed");
                    return;
                }

                sendError(exchange, 404, "Not found");
            } catch (IllegalArgumentException e) {
                sendError(exchange, 400, e.getMessage());
            } catch (Exception e) {
                sendError(exchange, 500, "Internal server error: " + e.getMessage());
            }
        }
    }

    private TodoPayload parsePayload(HttpExchange exchange) throws IOException {
        String body = readBody(exchange.getRequestBody());
        if (body == null || body.trim().isEmpty()) {
            throw new IllegalArgumentException("Request body must not be empty");
        }
        try {
            TodoPayload payload = gson.fromJson(body, TodoPayload.class);
            if (payload == null) {
                throw new IllegalArgumentException("Invalid JSON payload");
            }
            return payload;
        } catch (JsonSyntaxException e) {
            throw new IllegalArgumentException("Malformed JSON: " + e.getMessage());
        }
    }

    private long parseId(String raw) {
        try {
            long id = Long.parseLong(raw);
            if (id <= 0) {
                throw new IllegalArgumentException("Invalid todo id: " + raw);
            }
            return id;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid todo id: " + raw);
        }
    }

    private void sendJson(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = gson.toJson(body).getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendJson(exchange, status, Collections.singletonMap("error", message));
    }

    private String readBody(InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = is.read(buffer)) != -1) {
            out.write(buffer, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private byte[] loadResource(String path) {
        try (InputStream is = TodoServer.class.getResourceAsStream(path)) {
            if (is == null) {
                throw new IllegalStateException("Missing classpath resource: " + path);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = is.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Failed to load resource: " + path, e);
        }
    }

    private static class TodoPayload {
        String title;
        Boolean completed;
        String priority;
    }
}
