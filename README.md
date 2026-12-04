# AURUM API

## Phase 3 local mock connections

The `/api/v1/bank` API uses a replaceable `BankDataProvider` interface. The active `MockBankDataProvider` serves fictional Indian INR accounts and never contacts a financial institution. Setu is a provisional reference for a future Indian Account Aggregator consent flow; Finvu or another approved provider can replace the adapter. There is no live provider integration or claim of FIU eligibility.

Flyway V4 adds workspace-owned connection sessions, connections, accounts, balances, categories, and transactions. All routes require the existing Firebase bearer token, and ownership comes only from the verified token's workspace. `GET /institutions` lists sample institutions; `POST /sessions` with an `institutionId` begins simulated consent; `POST /sessions/{id}/complete` connects. `GET /connections`, `/accounts`, and `/transactions` read data. Transactions accept optional `accountId`, `from`, `to`, `limit` (1–100), and `offset`. `POST /connections/{id}/sync` refreshes, `GET /connections/{id}/sync` shows status, and `DELETE /connections/{id}` disconnects. Sessions expire in ten minutes; sample consent expires in 30 days.

Unique database keys scoped by workspace, provider, account and external ID make repeated syncs idempotent. Expired, revoked and failure sample institutions exercise error states. No bank password, access token, or provider secret is used or stored. A future real adapter must use an encrypted server-side token vault with key rotation and revocation; this mock has no token to store. Real callbacks, consent artifacts, provider webhooks, retention policy, pricing, legal entity, FIU eligibility or regulated partner, onboarding and certification require separate review and explicit approval. Production deployment remains separate.

Java 21, Spring Boot, PostgreSQL and Flyway API for a simulated banking workspace. No real bank connections, cards or payments exist.

## Local setup

Copy `.env.example` to `.env` and choose local PostgreSQL credentials, then run `docker compose up -d`. Start with `DATABASE_PASSWORD=<your local password> mvn spring-boot:run` or the PowerShell equivalent. The default database is `jdbc:postgresql://localhost:15432/aurum_simulation`; the API listens on port 18081. The frontend should use `http://localhost:5173`.

The backend verifies Firebase ID tokens using Google's public keys. Set `FIREBASE_PROJECT_ID` to the same Firebase project used by the frontend. No Firebase service account key is required for this token verification. Firebase Authentication must have Email/Password and Google enabled. Unverified email identities are not accepted by the API.

The Keycloak container and realm files remain only for historical local development; they are not part of the active authentication path. Do not use Keycloak credentials for Firebase testing.

## API

`GET /api/v1/system` and `/actuator/health/readiness` are public. All other `/api/v1` endpoints require a valid Firebase Bearer token. `GET /api/v1/me` and `/api/v1/workspace` provision or fetch the caller's workspace using the verified token issuer and UID. `GET/PATCH /api/v1/profile` manage a display name of 1–100 characters. `GET/PATCH /api/v1/preferences` manage `emailNotifications`. `GET /api/v1/onboarding` returns status. `GET /api/v1/security/activity` returns the caller's workspace activity. No caller-supplied UID is accepted.

## Tests

Run `mvn --batch-mode test` for unit tests. Set `DATABASE_PASSWORD` and `AURUM_INTEGRATION_DB=true` to run the PostgreSQL integration test, which checks repeat provisioning, user isolation and protected API access. CI provides a disposable PostgreSQL service and runs the integration test. Production deployment and real bank integrations are future work.
