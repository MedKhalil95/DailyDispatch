# syntax=docker/dockerfile:1
# Build context is the repository root:  docker build -f dispatch-app/Dockerfile .

# 1) Compile the TypeScript frontend so the shipped JS can never be stale.
FROM node:22-alpine AS frontend
WORKDIR /fe
COPY dispatch-app/frontend/package.json dispatch-app/frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY dispatch-app/frontend/tsconfig.json ./
COPY dispatch-app/frontend/ts ./ts
RUN npx tsc -p tsconfig.json --outDir /fe/dist

# 2) Build the WAR (JSPs + Spring Boot + static assets).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
COPY --from=frontend /fe/dist/ dispatch-app/src/main/resources/static/js/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -pl dispatch-app -am -DskipTests package

# 3) Runtime: JRE only, non-root. Jasper compiles JSPs with its bundled ECJ, so no JDK is needed.
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /src/dispatch-app/target/dispatch-app-*.war app.war
USER app
# No EXPOSE on purpose: the app listens on $PORT (Render sets 10000; defaults to 5080 elsewhere).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Dfile.encoding=UTF-8"
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD wget -qO- http://localhost:${PORT:-5080}/healthz >/dev/null || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.war"]
