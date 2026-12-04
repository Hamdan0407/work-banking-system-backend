# Phase 7 local operations

## Database roles

Use a disposable PostgreSQL database for role acceptance tests. Preserve the user's existing volume. The migration owner applies Flyway and owns schema objects. The runtime role is a separate login named `aurum_runtime`. Set its password through an interactive `psql` prompt or an approved secret store. Do not place passwords in shell history or repository files.

After migrations, run `docker/runtime-grants.sql` as the migration owner. Configure `FLYWAY_USER` and `FLYWAY_PASSWORD` for migrations and `DATABASE_USER=aurum_runtime` plus `DATABASE_PASSWORD` for runtime connections. Repeat the grants after any migration that creates objects. The runtime role has table-specific write grants, read access to application tables, no Flyway writes, append-only authenticated audit access, and read-only emulator audit access. The local emulator observer uses a third login with schema USAGE and INSERT on only the `id`, `event_type`, `target_hash`, and `outcome` columns of `emulator_auth_event`. Test those privileges before starting a public deployment. The application must start successfully with the runtime login and a separate Flyway login before this setup is accepted for launch.

## Limits and reliability

The local API uses one-minute, per-IP and per-token limits with 429 and Retry-After. `AURUM_RATE_LIMIT_IP_PER_MINUTE` may set the local IP ceiling between 30 and 1000. The default is 300. Browser suites sharing one loopback IP may set it to 1000. The process-local map is bounded and cleared by time. A production fleet needs a shared gateway counter and a policy for trusted proxy IPs. Firebase login, reset, and verification requests go directly to Firebase and require Firebase-side abuse controls. The API can only meter its own related session and audit routes.

The test-only emulator observer has a bounded in-memory retry queue. It uses stable random event IDs, unique-key deduplication, exponential backoff, and a maximum of eight attempts. It reports queue overflow and exhausted retries without event content. Shutdown drains queued work until delivered or retries are exhausted. A process crash or extended outage can lose observations, so production needs a durable authenticated provider event stream. Queued records contain only an event type, outcome, and pseudonymous target digest.

API bodies are limited to 16 KiB. For bodies with no declared length, the application reads at most 16 KiB plus one byte before handing the buffered body to the controller. Tomcat limits request headers and form posts. A production ingress must independently bound request bytes, header count, connection time and concurrent requests. Multipart is disabled.

Actuator exposes health and info only. Readiness depends on the database indicator. A deliberate disposable-database pause returned readiness 503 while liveness stayed 200; readiness recovered after unpause. A deliberate Flyway checksum mismatch prevented startup. The assistant returns an incomplete response if its provider fails or exceeds two seconds. A separate-context test confirmed graceful shutdown waits for an active request. The pre-auth observer is an independent process and does not make production audit guarantees.

## Secret scan scope

The local scan checks reachable Git revisions and build output for private-key markers, service-account JSON, live-key patterns, credentialed database URLs, and card-security fields. It prints paths only. The browser Firebase API key is a public project identifier and requires Firebase authorization and domain controls. A clean pattern scan does not certify that every possible secret is absent. If a secret is discovered in history, rotate it first, then plan history removal only with explicit repository-owner approval.
