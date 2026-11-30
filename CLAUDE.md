# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

**Read `AGENTS.md` first** (binding rules, commands, layering, boundaries). This file only adds context it does not spell out. Task status lives in `docs/plan.md` §4, not here.

## Commands not in AGENTS.md

```powershell
psql -X -w -v ON_ERROR_STOP=1 -U postgres -d <test_db> -f script/seed_demo.sql
psql -X -w -v ON_ERROR_STOP=1 -U postgres -d <test_db> -f script/tests/schema-smoke.sql   # also email-uniqueness.sql
powershell -File src/admin/check-users.ps1   # headless Admin in-memory checks (also check-statistics.ps1, check-demo-data.ps1)
```

The `mvn compile exec:java -Dexec.mainClass=...` commands for Admin/Server in `AGENTS.md` are unverified: `pom.xml` only declares `javafx-maven-plugin` (mainClass `user.UserLoginApp`), no `exec-maven-plugin`. Check before relying on them; `pom.xml` is shared with Minh.

Runtime config: copy `server.properties.example` → `server.properties` (override path with `-Dserver.config=...`) and `client.properties.example` → `client.properties` (host/port/timeout only). Neither real file is committed.

## Build layout quirks

- Non-standard dirs: `<sourceDirectory>src</sourceDirectory>` and `<testSourceDirectory>test</testSourceDirectory>`. Packages are top-level (`admin`, `user`, `server.*`, `shared.*`); there is no `com.chatapp` path.
- CSS/FXML/images under `src/` are copied as resources and load as classpath resources (`/admin/admin.css`, `/user/theme.css`).
- One module builds three fat JARs via three `maven-shade-plugin` executions with Main-Class `server.ServerLauncher`, `admin.AdminLauncher`, `user.UserLauncher`. The `*Launcher` classes avoid "JavaFX runtime components are missing". `admin.AdminLauncher` is referenced in `pom.xml` but not written yet (Task H5).

## Architecture

`Server.jar` (TCP + PostgreSQL) and two JavaFX clients that talk to it only over the socket; clients never touch the DB.

**Wire protocol** (`docs/protocol.md`, ADR-002): NDJSON over raw TCP, UTF-8, one JSON object per line. `shared.SocketRequest` (`action`, `session_id`, `payload` as `JsonElement`) and `shared.SocketResponse` (`action`, `status`, `error`, `payload`). `shared.SocketAction` must stay 1:1 with `docs/protocol.md`; payload DTOs are records in `src/shared/dto/`.

**Server request path:** `ServerApplication` (accept loop, one virtual thread per client) → `network.ClientHandler` → `dispatcher.Dispatcher` → handler → Service → DAO.

- `Dispatcher` is a route table: `dispatcher.register(SocketAction, BiFunction<SocketRequest, ClientSession, SocketResponse>)`. By naming convention it rejects `PUSH_*` from clients, requires login for everything except `AUTH_REGISTER/AUTH_LOGIN/AUTH_FORGOT_PASSWORD`, and requires an admin session for `ADMIN_*`. Unregistered actions return "not supported"; a handler's `RuntimeException` is logged and returned as a generic error.
- Login state lives in the per-connection `network.ClientSession`. `ClientHandler` compares `session.userId()` before/after each dispatch and registers/unregisters itself in `network.SessionManager` (`ConcurrentHashMap<Long, ClientHandler>` with online/offline callbacks). A handler signals login/logout by mutating the session.
- `PUSH_*` messages go out via `SessionManager` (`sendToUser`, `forceDisconnect`).
- `server.config.ServerConfig` groups `DbConfig`/`MailConfig`/`LlmConfig`/KEK and masks secrets in `toString()`; `server.dao.DbConnectionFactory` builds connections from it; `server.util.PasswordUtil` wraps BCrypt.

**Decisions to know before implementing** (`docs/adr/`): ADR-005 admin RBAC, `OPEN_APP` idempotency by client `session_id` UUID, `pg_advisory_xact_lock(-1::bigint)`; ADR-006 one-sided DM deletion via watermark; ADR-007 server-side AES-GCM (per-group DEK wrapped by KEK, 12-byte IV); ADR-008 LLM via JDK `HttpClient` in OpenAI format.

## Notes

- `AGENTS.md` cites `docs/ui-spec/base-ui-spec.md`; the real path is `docs/user-spec/base-ui-spec.md`. Its naming examples `CHAT_SEND_DM` / `ACCOUNT_LOCKED` are `DM_SEND` / `PUSH_ACCOUNT_LOCKED` in `SocketAction`.
- UI copy, log messages and server error strings are Vietnamese; keep new user-facing text consistent.
