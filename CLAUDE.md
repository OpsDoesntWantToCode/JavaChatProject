# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

**Read `AGENTS.md` first.** It is the binding rulebook for every AI assistant on this project (tech stack lock, ownership boundaries, no commit/push without explicit instruction, no new dependencies, no `javafx.*` in `server`/`shared`, SQL only in DAOs via `PreparedStatement`). This file adds the architectural context that AGENTS.md does not spell out; it does not repeat those rules.

## Commands

```powershell
mvn clean compile                                                   # build everything
mvn test                                                            # JUnit 5 (tests live in test/, not src/test/)
mvn test -Dtest=DispatcherTest                                      # single class
mvn test -Dtest=DispatcherTest#methodName                           # single method
mvn clean package                                                   # -> target/Server.jar, Admin.jar, User.jar (shade)
mvn javafx:run                                                      # User app (user.UserLoginApp)
mvn compile exec:java -Dexec.mainClass="admin.AdminApplication"     # Admin app
mvn compile exec:java -Dexec.mainClass="server.ServerApplication"   # TCP server
```

Database (PostgreSQL 16+, run against a scratch DB):

```powershell
psql -X -w -v ON_ERROR_STOP=1 -U postgres -d <test_db> -f script/database.sql
psql -X -w -v ON_ERROR_STOP=1 -U postgres -d <test_db> -f script/seed_demo.sql
psql -X -w -v ON_ERROR_STOP=1 -U postgres -d <test_db> -f script/tests/schema-smoke.sql   # also email-uniqueness.sql
```

`src/admin/check-*.ps1` are headless PowerShell checks for the Admin in-memory stores/statistics (no DB, no UI); run e.g. `powershell -File src/admin/check-users.ps1`.

Runtime config: copy `server.properties.example` → `server.properties` (server; override path with `-Dserver.config=...`) and `client.properties.example` → `client.properties` (clients; host/port/timeout only). Neither real file is committed.

## Build layout quirks

- Maven uses non-standard dirs: `<sourceDirectory>src</sourceDirectory>` and `<testSourceDirectory>test</testSourceDirectory>`. Packages are top-level (`admin`, `user`, `server.*`, `shared.*`) — there is no `com.chatapp` package path.
- CSS/FXML/images under `src/` are copied as resources, so stylesheets load as classpath resources (e.g. `/admin/admin.css`, `/user/theme.css`).
- One Maven module produces three fat JARs via three `maven-shade-plugin` executions, each with its own Main-Class: `server.ServerLauncher`, `admin.AdminLauncher`, `user.UserLauncher`. The `*Launcher` classes exist so JavaFX apps start from a plain classpath without "JavaFX runtime components are missing". Note: `admin.AdminLauncher` is referenced in `pom.xml` but not yet written (planned in Task H5 of `docs/plan.md`).

## Architecture

Three processes: `Server.jar` (TCP + PostgreSQL) and two JavaFX clients (`Admin.jar`, `User.jar`) that talk to it only over the socket — clients never touch the DB.

**Wire protocol** (contract in `docs/protocol.md`, ADR-002): NDJSON over raw TCP, UTF-8, one JSON object per line. Envelopes are `shared.SocketRequest` (`action`, `session_id`, `payload` as raw `JsonElement`) and `shared.SocketResponse` (`action`, `status`, `error`, `payload`). `shared.SocketAction` is the enum of every action and must stay 1:1 with `docs/protocol.md`. Payload DTOs are records in `src/shared/dto/`.

**Server request path:**
`ServerApplication` (accept loop, one virtual thread per client) → `network.ClientHandler` (reads a line, calls dispatcher, writes response under `writeLock`) → `dispatcher.Dispatcher` → handler → Service → DAO.

- `Dispatcher` is a route table: handlers are registered with `dispatcher.register(SocketAction, BiFunction<SocketRequest, ClientSession, SocketResponse>)`. Before routing it enforces, by naming convention: `PUSH_*` actions are rejected from clients; everything except `AUTH_REGISTER/AUTH_LOGIN/AUTH_FORGOT_PASSWORD` requires an authenticated `ClientSession`; `ADMIN_*` requires an admin session. Unregistered actions return a "not supported" error, and any `RuntimeException` from a handler is logged and turned into a generic error response. New action prefixes therefore inherit these rules automatically.
- Login state lives in the per-connection `network.ClientSession`. `ClientHandler` compares `session.userId()` before/after each dispatch and registers/unregisters itself with `network.SessionManager` (`ConcurrentHashMap<Long, ClientHandler>`, with online/offline callbacks for friend-status broadcast). A handler signals login/logout simply by mutating the session.
- Server pushes (`PUSH_*`) are sent via `ClientHandler.sendResponse(...)` on the target user's handler obtained from `SessionManager`.
- `server.config.ServerConfig` is a record grouping `DbConfig`/`MailConfig`/`LlmConfig`/KEK and masks secrets in `toString()`; `server.dao.DbConnectionFactory` builds connections from it; `server.util.PasswordUtil` wraps BCrypt.

**Current state (start of the 80% milestone):** the network core, dispatcher, config and tests exist, but no Service/DAO/route handlers are registered yet (`ServerApplication.main` builds an empty `Dispatcher`). Both UIs still run on in-memory mock data (`admin.AdminDemoData` / `AdminUserStore`, `user.ChatMockRepository`) and do not import `server` or `shared`. The remaining tasks (DAOs/services per area, `AdminSocketClient`, `UserSocketClient`, wiring screens) are tracked in `docs/plan.md` §4.

**Design decisions worth knowing before implementing features** (see `docs/adr/`):
- ADR-005: admin auth/RBAC, `OPEN_APP` idempotency keyed by the client `session_id` UUID (kept across reconnects), and `pg_advisory_xact_lock(-1::bigint)` when changing admin account state.
- ADR-006: one-sided DM deletion via a per-user watermark rather than deleting rows.
- ADR-007: group messages encrypted server-side with AES-GCM (per-group DEK wrapped by the KEK from config, 12-byte IV).
- ADR-008: LLM calls via JDK `HttpClient` using the OpenAI chat-completions format.

Schema (13 tables) is documented in `docs/database/schema.md`; `script/database.sql` is the source DDL.

## UI work

- Admin: window 1000x700, tokens and layout in `docs/admin-spec/admin-design-system.md` + `src/admin/admin.css`.
- User: 8-point grid and chat palette in `docs/user-spec/base-ui-spec.md` + `src/user/theme.css` (AGENTS.md's `docs/ui-spec/` path is stale).
- UI copy, log messages and server error strings are in Vietnamese; keep new user-facing text consistent.
