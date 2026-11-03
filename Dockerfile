FROM node:24.15.0-alpine AS frontend
WORKDIR /build/frontend
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9.11-eclipse-temurin-21 AS backend
WORKDIR /build
COPY backend/pom.xml ./
RUN mvn -B dependency:go-offline
COPY backend/src ./src
COPY --from=frontend /build/frontend/dist ./src/main/resources/static
RUN mvn -B package -DskipTests

FROM eclipse-temurin:21.0.13_9-jre-alpine
RUN apk add --no-cache curl && addgroup -S linklens && adduser -S linklens -G linklens
WORKDIR /app
COPY --from=backend --chown=linklens:linklens /build/target/linklens-1.0.0.jar app.jar
USER linklens
ENV PORT=8080 JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=3s --start-period=90s --retries=3 CMD curl -fsS "http://localhost:${PORT}/healthz" || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
