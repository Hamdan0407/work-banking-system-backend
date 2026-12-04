# Phase 7 Stage A local audit

## Review performed

All `/api/v1` controllers were enumerated and traced through their services and SQL queries. The reviewed surfaces were workspace/profile/preferences/activity, bank connections/accounts/transactions, finance categories/transactions/summaries/insights/budgets/goals/contributions/reminders, simulated recipients/payments/transfers/refunds/cards, guidance/risks/reviews/security/audit events, system status, and Actuator health probes. Request authorization is centralized in Spring Security. Workspace identifiers come from verified Firebase issuer and UID. SQL reads and writes on owned resources carry workspace predicates. The deliberate peer transfer route credits a second account only after the recipient has issued a local receive code. No card PAN, CVV or PIN is stored or returned by the mock card model.

Token review covered the production RS256 decoder's issuer, audience, subject, time and email-verification checks and the local emulator decoder's lookup. Existing browser tests reject missing and invalid tokens and test session expiry. Local integration tests exercise two-user ownership. The stateless bearer-token API has CSRF disabled. No cookie-based API session is used. CORS has one configured origin and no wildcard. Actuator exposure is limited to health and info. Health readiness uses the datasource health indicator. Startup runs Flyway and JPA validation, so migration or database failure prevents readiness.

Payment and finance amounts use BigDecimal, scale and bound checks. Idempotent operations use workspace-scoped request keys or unique sync keys. Payment and card transitions are explicit. Guidance requests have a per-workspace database quota, bounded executor and two-second provider timeout. The test-only auth observer uses a dedicated insert-only database role during the browser suite. Its input is from emulator operations, not a browser audit endpoint. Audit feed selection requires a verified workspace and emulator session.

## Findings fixed

- Production startup previously accepted an enable flag while only mock providers were registered. It now always fails closed until real providers and production-specific wiring exist. Test covers both flag values.
- Simulated payment method and source-account queries had incomplete workspace join predicates. Their joins now include workspace ownership. Cross-user peer transfer behavior remains covered by Playwright.
- The API lacked an explicit request body admission limit and some response headers. Requests with declared or unknown-length bodies over 16 KiB receive 413. Unknown-length bodies are buffered up to 16 KiB plus one byte. Tomcat header and form limits are 16 KiB. Multipart is disabled. `X-Content-Type-Options`, frame denial and no-referrer headers are configured. Unit tests cover declared and unknown-length rejection.
- The runtime login and Flyway login are separated. The runtime grant script uses table-specific writes, append-only authenticated audit access and read-only emulator audit access. A disposable PostgreSQL integration test checks grants.
- A bounded, process-local pre-auth observation queue retries database writes with stable event IDs and backoff. Tests cover recovery, exhaustion and queue limits.
- API rate limits return 429 and Retry-After; per-IP and per-credential tests cover limit enforcement and recovery.
- Readiness now includes the database indicator. A deliberate disposable database pause returned readiness 503 while liveness stayed 200, and recovery restored readiness. A migration checksum failure prevented startup. An active-request test confirmed graceful shutdown waits for completion.

## Remaining local limitations

- The separate runtime role and Flyway owner were tested on disposable PostgreSQL. The regular Compose installation still needs automated role provisioning. The emulator writer has INSERT on four columns only in the tested harness.
- The local pre-auth queue is in memory. A process crash or outage beyond the retry budget can lose observations; it logs exhaustion without sensitive payloads. Production needs a durable trusted event source, retention policy and operator alerting.
- API limits are process-local and Firebase auth calls go directly to Firebase. Production needs shared edge and per-identity limits, proxy IP policy and Firebase abuse controls.
- A production ingress still needs independent byte, connection and concurrency limits. The frontend bundle has not undergone performance profiling.
- No backup/restore procedure, incident alerting or production error tracker has been tested. Real-provider retries and circuit breakers require provider contracts.
- Historical Git and local build-artifact pattern scans found no candidate private keys, live-key patterns, credentialed database URLs or card-security fields. Pattern scans cannot certify absence of all secrets. No deployed artifact exists. Firebase Emulator logs can contain one-time email links and need restricted local access.

## Launch blockers

Production mode is intentionally disabled. AURUM is a portfolio/demo platform and is not a licensed bank. Real account access requires an eligible regulated partner and approved provider. Real payments and cards require compliant integrations and security review. Production Firebase authorized domains and provider settings, the trusted pre-auth audit source, runtime database privileges, backups, monitoring, hosting and public-domain CORS must be configured and tested before a public launch. AI explanations are assistance, and risk flags are indicators rather than confirmed fraud.

## Local validation on 2026-12-02

- `mvn --batch-mode verify` against disposable PostgreSQL: 31 tests, 0 failures, 0 errors, 0 skipped; Flyway validated and applied all 9 migrations.
- `npm test -- --reporter=dot` against Java, disposable PostgreSQL with separate Flyway/runtime/audit roles, and Firebase Auth Emulator: 12 passed, 0 failed, 0 skipped. The launcher also ran 3 audit-outbox checks, all passed.
- `npm run typecheck` and `npm run build`: passed. `npm audit --omit=dev --audit-level=high`: 0 vulnerabilities.
- Historical Git and local backend/frontend build-output pattern scans: 0 candidate paths. These scans do not replace a dedicated secret scanner or an independent production artifact review.
- No production deployment, provider, Firebase audit source, or ingress was tested. Those remain production blockers.
