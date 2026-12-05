# Daily Dispatch — Spring Boot edition

Manager / employee / delegation dispatch board for the Tunis agency, ported from .NET 8 to
**Spring Boot 3.3 (Java 21)** with **JSP** views. Same two-service architecture as before:

```
 Browser ──HTTPS──▶ Caddy ──▶ dispatch-app (:5080) ──REST + X-Service-Token──▶ auth-service (:5087)
                                   │                                               │
                                   └────────────── PostgreSQL ◀────────────────────┘
                                     (tasks, locations, live GPS, sessions)   (accounts, BCrypt hashes)
```

| Module | What it does |
|---|---|
| `auth-service` | Accounts, BCrypt password check, brute-force lockout. Service-to-service only. |
| `dispatch-app` | Pages (JSP), REST API, Socket.IO-compatible realtime, hotel search, DB. Packaged as an executable **WAR**. |
| `dispatch-app/frontend` | The TypeScript sources; compiled JS lives in `src/main/resources/static/js`. |

## Run it locally (no Docker, no Postgres)

Needs JDK 21 and Maven. Dev uses an embedded H2 file database and the old demo passwords.

```bash
mvn -B -DskipTests package
java -jar auth-service/target/auth-service-1.0.0.jar      # terminal 1  → :5087
java -jar dispatch-app/target/dispatch-app-1.0.0.war      # terminal 2  → :5080
```
Open <http://localhost:5080/login> (`manager` / `Manager@2026`, `hossam` / `Hossam@123`, …).
Frontend changes: `cd dispatch-app/frontend && npm ci && npm run build`.

## Production (Docker Compose)

```bash
cp .env.example .env        # fill in the secrets (openssl rand -base64 32), set DOMAIN
docker compose up -d --build
docker compose logs auth-service | grep -A14 "INITIAL CREDENTIALS"   # only if you left passwords blank
```
Caddy obtains the HTTPS certificate automatically for `DOMAIN` (DNS must point at the host, ports 80/443 open).
Postgres and auth-service are not published. Data lives in the `pgdata` volume — **back it up** (`pg_dump`).

### Migrating the old .NET data
```bash
mkdir import && cp /path/to/dispatch-data.json import/
# in .env:  DISPATCH_LEGACY_IMPORT_FILE=/import/dispatch-data.json
docker compose up -d --build
```
Locations are merged by name; tasks are imported only while the tasks table is empty (safe to leave set).
Accounts are **not** migrated — they are created fresh on first start with the passwords from `.env`.

## Configuration

| Variable | Service | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE=prod` | both | Postgres, no demo passwords, required secrets, secure cookies |
| `DB_URL` `DB_USER` `DB_PASSWORD` | both | JDBC connection (prod) |
| `AUTH_SERVICE_TOKEN` | both | Shared secret; auth-service **refuses to start in prod without it** |
| `AUTH_SERVICE_URL` | dispatch | default `http://localhost:5087` |
| `AUTH_BOOTSTRAP_PASSWORDS_<USER>` | auth | Initial password per account (first start only) |
| `SESSION_COOKIE_SECURE` | dispatch | `true` in prod (needs HTTPS) |
| `GEOCODING_COUNTRY_CODES` | dispatch | Hotel search restricted to these countries; default `tn`; **blank = worldwide** |
| `DISPATCH_ALLOWED_ORIGINS` | dispatch | Extra WebSocket origins (same-origin always works) |
| `DISPATCH_LEGACY_IMPORT_FILE` | dispatch | One-time import of the old `dispatch-data.json` |

Reset a password: `PUT /api/users/<name>/password` on auth-service with header `X-Service-Token`
and body `{"password":"..."}` (10–72 chars), e.g. from inside the Docker network.

## What changed besides the language

* **Database + migrations** (PostgreSQL, Flyway) instead of a JSON file; tasks use optimistic locking so two
  people editing one task can't silently overwrite each other.
* **Passwords**: BCrypt (was plain), constant-time unknown-user check, lockout after 5 failures / 60 s,
  service token between the two services, no default passwords outside dev.
* **CSRF protection** on every state-changing request (the frontend now sends `X-XSRF-TOKEN`); cookies are
  `HttpOnly`/`SameSite=Lax`/`Secure`; sessions are stored in the database (survive restarts, 7-day timeout).
* **Realtime requires a signed-in session** (previously anyone could open the socket and receive every task).
  Your unmodified `socket.io-client` still works: WebSocket and long-polling are both implemented.
* **"Today" uses `Africa/Tunis`**, not the container's UTC clock.
* API calls without a session now get `401` (the page redirects to sign-in) instead of a login-page redirect.
* Hotel search: results cached 6 h, outbound calls spaced ≥ 1 s (Nominatim policy), manager-only.
  **Correction:** my earlier .NET version's comment said results were "biased, not restricted" to Tunisia —
  `countrycodes=tn` actually *restricts* them. It is now explicit and configurable (see table).
* Input validation: time must be `HH:mm`, coordinates in range, lengths capped, reassigning a task validates the employee.

## JSP notes

JSP only works from a **WAR** (Tomcat can't see JSPs inside a nested jar), hence `dispatch-app.war` — still run with
`java -jar`. Pages live in `dispatch-app/src/main/webapp/WEB-INF/jsp/`. Each JSP compiles on its first request
(about a second), then is cached. All user text goes through `<c:out>`; `window.APP_USER` is JSON-escaped for
`<script>` context (`JsonForScript`, unit-tested).

## Tests

`mvn verify` runs: realtime hub, validation rules, lockout, script-escaping, and a full-application test
(Flyway ↔ JPA schema check, JSP routing, role/CSRF rules). `tools/socketio-e2e/run.sh` runs the **real**
`socket.io-client` against the realtime hub over both transports.

## Known limits

* Realtime and lockout counters are per-instance: run **one** replica of each service (sessions and data are
  already shared via Postgres, so scaling later means adding a broker for the realtime hub).
* Sign-out is a GET link (as before), so a hostile page could force a sign-out. No Content-Security-Policy yet
  (the pages load Leaflet/Socket.IO from CDNs and use inline bootstrap script).
* Logs are plain text; add a JSON log layout if you ship them to a log platform.
