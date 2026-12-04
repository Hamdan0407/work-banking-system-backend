# Local payment and card simulation

Use Cards or Transactions & payments in a verified workspace. Connect a mock institution before creating an operation. All amounts are in INR. No real money moves. Cards are fictional.

## Accounts, recipients and posting

A payment recipient is a workspace-local merchant label. A transfer recipient references an owned account or an account whose owner issued a receive code. Treat a receive code as permission to direct a simulated credit to that destination. It grants no account read or debit permission. Incoming transfers post to the receiving workspace. Both transfer legs carry the TRANSFER category.

V6 adds operation, recipient, receive-code, card and event tables. The unique workspace/request-key pair identifies an intent. Sending the same key and payload returns the existing intent. A conflicting payload returns 409. Row locks serialize confirmation and refunds. Successfully posting an operation, updating the account balance, and recording its status happen in one database transaction. The balance delta survives mock-provider sync. V7 excludes both legs of fully refunded demo payments from historical spending reports while keeping both in the transaction history.

## Authenticated endpoints

All paths start with /api/v1/demo. Firebase supplies the workspace identity. Production mode rejects this API.

- GET methods lists active connected accounts. POST methods/{id}/receive-code issues a simulated receiving address.
- GET and POST recipients list and create workspace recipients.
- POST operations creates a REVIEW intent. GET operations?kind=PAYMENT&page=0 or kind=TRANSFER returns twenty records. GET operations/{id} includes status events.
- POST operations/{id}/confirm records SUCCESS, FAILED or PENDING. A simulated timeout stays pending. Insufficient funds fails without posting. POST operations/{id}/cancel cancels REVIEW or PENDING. POST operations/{id}/refund reverses a successful payment once. Transfers cannot be refunded.
- GET cards supplies fictional debit and credit cards. GET cards/{id} returns safe metadata. POST cards/{id} accepts FREEZE, UNFREEZE, CONTROLS, LOST, STOLEN or REPLACE. Replacement retires the previous card. GET cards/{id}/activity?page=0 returns twenty events.
- Card controls use an explicit confirmation dialog. Only a mock reference, last four digits, expiry, status and controls are stored. Cards do not authorize account-based payments, so recorded card spending starts and stays at zero.

## Running locally

Use the Phase 4 local setup with DATABASE_URL pointing to a disposable PostgreSQL database named aurum_simulation, DATABASE_USER and DATABASE_PASSWORD supplied privately, and AURUM_INTEGRATION_DB=true. Run mvn --batch-mode verify in the backend. For browser checks start the resulting JAR with AURUM_FIREBASE_EMULATOR_URL=http://127.0.0.1:9099 and FRONTEND_ORIGIN=http://127.0.0.1:5173. Run npm run typecheck, npm run build and npm test in the frontend. Playwright starts the Auth Emulator and Vite.

SimulationController delegates to SimulationService, which resolves the verified workspace and owns the transaction. PaymentProvider, TransferProvider, PaymentMethodProvider and CardProvider define the application boundary. OperationDirectory resolves an existing operation by workspace and ID. SimulationProvider implements those contracts using PostgreSQL and deterministic outcomes. No external payment or card-network call occurs. A real provider requires separate onboarding, production tokenization, issuer permissions, settlement and reconciliation, authenticated webhooks, rate limiting, stronger customer confirmation, and security and compliance review. This simulation provides no PCI certification.