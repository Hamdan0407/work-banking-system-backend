# Phase 6 architecture plan

The authenticated assistant accepts a closed catalogue of questions. Resolve the workspace from the verified token, select the aggregates needed for that question, and pass a typed snapshot to a replaceable local provider. The provider has no JDBC, authentication, HTTP or financial command dependency. The response includes the reporting period, sources and data limitations.

Insight rules and risk rules evaluate existing local financial records separately. Persist explanations with workspace-scoped uniqueness and preserve user review decisions across evaluations. Indicators are observations for review. A review changes only the observation status. Security events record a closed action vocabulary and safe internal references. The browser displays these records and never executes assistant text.

Use new Flyway migrations, PostgreSQL integration tests and the Firebase Auth Emulator. Verify the frontend typecheck and build, Maven with database tests enabled, and the full Playwright suite. Use disposable PostgreSQL for validation.

Production requires privacy and retention policies, provider review, real MFA enrollment and verification, centralized protected audit storage, and operational monitoring. The local assistant provides educational summaries of fictional INR data. It does not provide professional financial advice or process money.
## Local operation

Use Insights for financial questions and observations. Use Security & settings for risk review, session details and security events. Every guidance endpoint is below /api/v1/guidance and uses the existing Firebase bearer authentication. The workspace is resolved by issuer and subject. No endpoint accepts a workspace parameter. Production workspaces are excluded.

| Method and path | Purpose |
| --- | --- |
| POST /assistant | One question, maximum 120 characters. Accepts an allowlisted question or intent code. |
| GET /insights and GET /risks | Evaluate local observations and return a page of 20, newest first. |
| POST /insights/{id}/dismiss | Persist the owner's dismissal. |
| POST /risks/{id}/review | Set REVIEWED (recognized), DISMISSED, or CONFIRMED_BY_USER (user marked suspicious). |
| GET /security | Email verification and authenticated session time, MFA integration status. |
| GET /events | Page of 20 safe audit records. Optional action filter. |
| POST /session-events | Record an allowlisted client-reported session event. |

SPENDING and SUMMARY use completed INR postings from active accounts. Transfers, pending activity and refunded spending follow Phase 4–5 reporting rules. CATEGORY and CHANGE compare the current month to date with the corresponding days of the previous month. BUDGET compares the monthly FOOD limit with completed food expenses. SAVINGS means tracked goal contributions, not income minus expenses. RECURRING counts active reminders due today through seven days ahead. Missing history limits what can be inferred. Inputs omit merchant names, notes, identity, account identifiers and raw questions. Fixed templates generate explanations. No model or external API receives data.

A database quota permits 20 requests per workspace per minute. The provider runs separately with two workers, a bounded queue and a two-second deadline. Errors, saturation and timeouts return a structured unavailable answer.

## Observations and review

Rules compare spending and individual categories across periods, report 80% budget usage (HIGH above limit), goals within 30 days of target, newly added reminders, three or more reminders due in seven days, three failures today, expenses above three times the historical average (minimum three earlier expenses), and simulated balance decline relative to the provider snapshot. Stored explanations and evidence describe a detection at evaluation time. A dismissal persists on subsequent evaluation of the same observation.

Risk records reference individual operations. A large amount scores 70, three operations in five minutes score 55, three failures in an hour score 75, and a new recipient after three successes scores 35. Scores are rule weights, not probabilities. Scores of 70 or more are HIGH. Each trigger is independently reviewable. Rules do not infer device, location or card-channel anomalies without source data. A user marking something suspicious records that user's opinion only.

## Authentication and audit

Sensitive payment/transfer confirmation, card changes and preference changes require a verified session authenticated within fifteen minutes. Reauthenticate by signing out and signing in. Existing payment review and card confirmation remain available. Local MFA displays “MFA not configured”. A production MfaStatusProvider must integrate trusted Firebase factor enrollment and verified second-factor claims. Device details are unavailable locally.

Audit records carry a workspace actor or rule-engine designation, safe action, resource type, internal resource reference, outcome and timestamp. The API masks references to their final six characters. Successful session and verified-email observations deduplicate by authentication time. Login here means a verified session reaching the workspace API, not an authoritative Firebase sign-in log. Client-reported reset and logout requests are labeled accordingly. Rejected API authentication and authorization increment bounded server metrics without associating an unverified caller with a workspace. Pre-authentication password failures and anonymous reset requests occur at Firebase and require provider-side security logs in production. No normal user endpoint edits audit history.

Local records persist for the database lifetime. The disposable test database is removed after validation. The quota table retains one counter per workspace. No prompt or answer history is stored. Before production, define and enforce separate retention periods and disposal procedures for audit and financial observations, restricted operational access, anonymization, export and incident review. Audit immutability against database administrators and scheduled retention are production work.

## Validation

Use the existing frontend local environment. Start PostgreSQL with a disposable aurum_simulation database. Supply DATABASE_URL, DATABASE_USER and DATABASE_PASSWORD locally. Set AURUM_INTEGRATION_DB=true for mvn --batch-mode verify. Flyway validates and applies V8 during startup. Run npm run typecheck and npm run build from the frontend. For npm test, run the compiled backend on port 18081 with AURUM_FIREBASE_EMULATOR_URL=http://127.0.0.1:9099 and FRONTEND_ORIGIN=http://127.0.0.1:5173. Playwright starts Vite and the Auth Emulator.

External AI would require an approved provider boundary, reviewed prompts and schema validation, privacy assessment, vendor data-processing terms, evaluation for misleading answers and separate production tests. The local provider has no financial command tools.
