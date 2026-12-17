FROM maven:3-eclipse-temurin-8 AS builder
WORKDIR /app

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B clean package

FROM eclipse-temurin:8-jre
WORKDIR /app

ENV PORT=8080
ENV TODO_DB_PATH=/app/data/todo.db

RUN mkdir -p /app/data
COPY --from=builder /app/target/ops-relay-todo-demo-1.0.0.jar /app/app.jar

EXPOSE 8080
VOLUME ["/app/data"]

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
