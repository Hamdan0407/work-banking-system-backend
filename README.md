# AURUM API — Phase 1

Java 21, Spring Boot, PostgreSQL, Flyway and Keycloak. This foundation has no real banking integrations or payments.

## Local setup

1. Copy `.env.example` to `.env` and choose unique local passwords. Never commit `.env`.
2. Run `docker compose up -d` from this repository.
3. Set `DATABASE_PASSWORD` to the same Postgres password and run `mvn spring-boot:run`. If your JVM reports `Asia/Calcutta` and PostgreSQL rejects that alias, set `JAVA_TOOL_OPTIONS=-Duser.timezone=Asia/Kolkata`.
4. Start the frontend at `http://localhost:5173` (use localhost, not 127.0.0.1, for the Keycloak redirect).
5. Register a local account through Keycloak, sign in, then create an empty workspace.

The API listens on port 18081 and Keycloak on 18080. The public `GET /api/v1/system` reports the operating mode. `GET /actuator/health/readiness` is the readiness probe. `POST /api/v1/me` creates only the caller's workspace; `GET /api/v1/me` reads only that workspace. API responses include an `X-Request-ID`; logs use structured JSON.

Use `AURUM_MODE=sandbox` with `DATABASE_URL=jdbc:postgresql://localhost:15432/aurum_sandbox` for sandbox mode. Production requires a separate deployment and `AURUM_PRODUCTION_ENABLED=true`; do not enable it for local testing. The database name must match the mode.

## Decision record ADR-001

Start with a modular API, separate databases by mode, Keycloak OIDC and JWT audience validation. This prevents a demo session from being accepted as an API identity and avoids service fragmentation before there are integrations to deploy. The simulated account data in the frontend remains visibly separate and cannot be read through the authenticated API.
