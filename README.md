# ops-relay-todo-demo

用于测试 `ops-relay` 问题分析与 Bug 修复能力的轻量级 Java 8 Web TodoList Demo。

## 技术栈

- **Java 8 (JDK 1.8)** + **Maven**（`maven.compiler.source=1.8`、`maven.compiler.target=1.8`）
- **SQLite + 原生 JDBC**（`org.xerial:sqlite-jdbc` + `java.sql.*`），启动时自动建表并持久化数据
- **内嵌 Web 服务**：JDK 内置 `com.sun.net.httpserver.HttpServer`，提供网页版前端页面（HTML/CSS/JS）及 REST/JSON API
- **单元测试**：JUnit 4（覆盖 JDBC CRUD、数据持久化与 HTTP 接口行为）

## 使用 Docker 运行与测试（推荐，无需本机安装 JDK 1.8 / Maven）

### 1. 在 JDK 8 + Maven 容器中运行单元测试

```bash
docker run --rm \
  -v "$(pwd)":/app \
  -w /app \
  maven:3-eclipse-temurin-8 \
  mvn test
```

### 2. 构建并启动应用容器

```bash
docker build -t ops-relay-todo-demo .
docker run --rm -p 8080:8080 -v ops-relay-todo-data:/app/data ops-relay-todo-demo
```

启动后访问：`http://127.0.0.1:8080/`

## 本机 JDK 1.8 + Maven 运行与测试

如果本机已安装 JDK 1.8 与 Maven：

```bash
# 运行单元测试
mvn test

# 打包可执行 Fat JAR
mvn clean package

# 启动 Web 服务（默认端口 8080，SQLite 文件 data/todo.db）
PORT=8080 TODO_DB_PATH=data/todo.db java -jar target/ops-relay-todo-demo-1.0.0.jar
```

## REST API 说明

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/` | 网页版 TodoList 前端页面 |
| `GET` | `/health` | 健康检查，返回 `{"status":"ok"}` |
| `GET` | `/api/todos` | 获取全部 Todo 列表（按优先级 high -> medium -> low 排序，同优先级按 `id` 倒序） |
| `GET` | `/api/todos/{id}` | 获取单条 Todo |
| `POST` | `/api/todos` | 新增 Todo，请求体：`{"title":"待办内容","priority":"high"}`（`priority` 可选，仅支持 `high`/`medium`/`low`，默认 `medium`） |
| `PUT` / `PATCH` | `/api/todos/{id}` | 更新 Todo，请求体：`{"title":"新标题","completed":true,"priority":"low"}`（未传字段保持原值） |
| `POST` | `/api/todos/{id}/toggle` | 切换完成状态 |
| `DELETE` | `/api/todos/{id}` | 删除指定 Todo |

### curl 示例

```bash
# 新增
curl -s -X POST http://127.0.0.1:8080/api/todos \
  -H 'Content-Type: application/json' \
  -d '{"title":"测试 ops-relay 自动修复","priority":"high"}'

# 查询列表
curl -s http://127.0.0.1:8080/api/todos

# 切换完成状态
curl -s -X POST http://127.0.0.1:8080/api/todos/1/toggle

# 删除
curl -s -X DELETE http://127.0.0.1:8080/api/todos/1
```
