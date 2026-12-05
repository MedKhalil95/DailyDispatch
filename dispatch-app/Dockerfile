# syntax=docker/dockerfile:1
# Build context is the repository root:  docker build -f dispatch-app/Dockerfile .

# 1) Compile the TypeScript frontend
FROM node:22-alpine AS frontend
WORKDIR /fe
COPY dispatch-app/frontend/package.json dispatch-app/frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY dispatch-app/frontend/tsconfig.json ./
COPY dispatch-app/frontend/ts ./ts
RUN npx tsc -p tsconfig.json --outDir /fe/dist

# 2) Build the WAR
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
COPY --from=frontend /fe/dist/ dispatch-app/src/main/resources/static/js/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl dispatch-app -am -DskipTests package

# 3) Runtime
FROM eclipse-temurin:21-jre-alpine

# Create non-root user
RUN addgroup -S app && adduser -S app -G app

# Create /app and /app/data directory (in case you need H2 later)
RUN mkdir -p /app/data && chown -R app:app /app

WORKDIR /app
COPY --from=build /src/dispatch-app/target/dispatch-app-*.war app.war
RUN chown app:app app.war

USER app

EXPOSE 5080

# 👇 Force the prod profile here
ENV SPRING_PROFILES_ACTIVE=prod
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Dfile.encoding=UTF-8"

# Healthcheck using dynamic port
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD wget -qO- http://localhost:${PORT:-5080}/healthz >/dev/null || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.war"]