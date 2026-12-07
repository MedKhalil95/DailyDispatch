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
| `dispatch-app` | Pages (JSP), REST API, Socket.IO-compatible realtime, hotel search, DB. Packaged as an executable **WAR**. With `dispatch.auth.mode=local` it also hosts the accounts itself, so it can run **alone** (Render free tier). |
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

## Deploy on Render (free tier)

Render's free tier gives one small web service (512 MB RAM, 0.1 CPU) and one free Postgres, so this repo
ships a **single-service mode**: the `render` profile runs `dispatch-app` alone, with the accounts stored in
its own database. The two-service layout above is for Docker Compose / paid hosting.

**1. Clean up the failed attempt.** `Circular placeholder reference 'DB_PASSWORD:password'` means the
`DB_PASSWORD` variable on that service contains the text `${DB_PASSWORD:password}` instead of a password.
Delete the old service (or delete its `DB_*`, `AUTH_*` and `SPRING_PROFILES_ACTIVE=prod` variables) — the
Blueprint below sets everything itself, and you never type `${...}` into a Render variable.

**2. Push this folder to GitHub** (the repo root must contain `render.yaml`).

**3. Dashboard → New → Blueprint →** pick the repo **→ Apply.** Render creates the database and the web
service and wires `DATABASE_URL` for you. Allow ~10 minutes for the first build and several minutes for the first start: the free CPU is slow
(Render waits up to 15 minutes for the app to open its port).

**4. Get the passwords.** Service → *Environment* → reveal the `DISPATCH_AUTH_LOCAL_PASSWORDS_*` values
(Render generated them). Replace any with something memorable (≥ 10 characters) and save — the app restarts and
applies them. Sign in at `https://<your-service>.onrender.com/login`.

*Without the Blueprint* (creating the service by hand): New → Web Service → Docker, Dockerfile path
`./dispatch-app/Dockerfile`, Docker context `.`, instance type **Free**, then add these variables **as plain values**:

| Variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `render` |
| `DATABASE_URL` | the database's **Internal Database URL** (Render → your database → *Connections*), starts with `postgresql://` |
| `JAVA_TOOL_OPTIONS` | the value from `render.yaml` |
| `DISPATCH_AUTH_LOCAL_PASSWORDS_MANAGER` (and the other accounts) | a password of your choice, ≥ 10 characters |

`render.yaml` is **not** something to copy line-by-line into the dashboard: text such as
`name: dispatch-db, property: host` is Blueprint syntax, and pasted as a value it becomes the literal text.
The app now detects that mistake and stops with an explanation.

### Free-tier realities
| What | Effect | Mitigation |
|---|---|---|
| Sleeps after 15 min without traffic | First visit afterwards waits for a cold start (a Spring app on 0.1 CPU: **minutes**, not seconds) | Accept it, or ping `/healthz` every ~10 min (cron-job.org, UptimeRobot). Open live pages count as traffic too (socket heartbeats). |
| 750 free hours / month / workspace | One always-awake service ≈ 730 h — it fits, but leaves nothing for a second free service | Keep this the only free web service in the workspace |
| **Free Postgres expires 30 days after creation, no backups** | Tasks and accounts are deleted | `pg_dump` regularly, then either upgrade the database or point `DB_URL` / `DB_USER` / `DB_PASSWORD` at an external always-free Postgres (check Neon's / Supabase's current terms; use `?sslmode=require`) |
| 512 MB RAM | JVM is capped at 256 MB heap (see `render.yaml`); an out-of-memory restart is possible | Starter plan ($7/mo) removes the sleep and gives 0.5 CPU |
| Ephemeral disk | Nothing is stored on disk (it all lives in Postgres) | — |

Back up: `pg_dump "<External Database URL from the Render dashboard>" > backup.sql`.

### If a deploy fails
| Log message | Meaning / fix |
|---|---|
| `Circular placeholder reference 'DB_PASSWORD:password'` | A variable contains the text `${DB_PASSWORD:password}`. Delete the `DB_*` variables; use `DATABASE_URL` only. |
| `Driver org.postgresql.Driver claims to not accept jdbcUrl, jdbc:postgresql://name: …` | `DB_HOST` / `DB_PORT` / `DB_NAME` hold pasted Blueprint YAML. Delete them; set `DATABASE_URL` to the Internal Database URL. |
| `Connection refused` / `UnknownHostException` | Wrong URL, or the web service and database are in different regions (use the *Internal* URL; both must share a region). |
| `password authentication failed` | The password in `DATABASE_URL` is stale — copy the URL again. |

Read *Logs* (the first `ERROR` / `APPLICATION FAILED TO START` block names the property or bean).
`Port scan timeout` with no error = still booting (wait) or crashed before opening the port;
`Out of memory` / exit 137 = the instance is too small for the current heap setting.

## Configuration

| Variable | Service | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE=prod` | both | Postgres, no demo passwords, required secrets, secure cookies (two-service layout) |
| `SPRING_PROFILES_ACTIVE=render` | dispatch | Single-process mode for Render: accounts in this app's DB; `DB_HOST` `DB_PORT` `DB_NAME` `DB_USER` `DB_PASSWORD` (or one `DB_URL`) |
| `DISPATCH_AUTH_LOCAL_PASSWORDS_<USER>` | dispatch | `render` mode: account passwords, applied on every start (≥ 10 chars) |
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
