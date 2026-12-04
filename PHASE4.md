# Phase 4 local financial management

The finance API reuses Phase 3 `connected_account`, `account_balance`, and `bank_transaction` records. Flyway V5 adds user category overrides, monthly budgets, savings goals and contributions, and recurring reminders. Each new record carries a workspace ID; protected requests derive that workspace from the verified Firebase token. No bank credentials or real account data are used by the mock provider.

## API

All paths below are under `/api/v1/finance` and require a Firebase bearer token.

| Path | Methods | Purpose |
| --- | --- | --- |
| `/categories` | GET | Allowed categories |
| `/transactions` | GET | Search, owner-scoped filters, server pagination (max 100), date/amount sort |
| `/transactions/{id}/category` | PATCH | User override without changing provider data |
| `/summary` | GET | Current, previous, 3 or 6 months, or custom period |
| `/insights` | GET | Deterministic summaries, merchants, expenses, and notes |
| `/budgets`, `/budgets/{id}` | GET, POST, PATCH, DELETE | Monthly budget and progress |
| `/goals`, `/goals/{id}` | GET, POST, PATCH, DELETE | Savings goal tracking |
| `/goals/{id}/contributions` | GET, POST | Planning contribution history |
| `/goals/{id}/contributions/{entry}` | DELETE | Correct a planning entry |
| `/recurring`, `/recurring/{id}` | GET, POST, PATCH, DELETE | Reminder tracking |
| `/recurring/{id}/advance` | POST | Move the expected date by one frequency interval |

`/transactions` supports `search`, `accountId`, `category`, `direction`, `pending`, `from`, `to`, `minAmount`, `maxAmount`, `sort`, `order`, `page`, and `size`. Results are limited to active connections and the authenticated workspace. Invalid filter values return 400; inaccessible records return 404. Writes validate amounts and status. The database prevents duplicate active budgets for a category/month and duplicate active reminders linked to the same source transaction.

## Calculation rules

- All mock data is INR. Money is stored in `numeric(18,2)` and calculated with `BigDecimal` in Java. Currency columns allow a later multi-currency design; the current summary only uses the mock INR accounts. Amounts in different currencies must not be summed before conversion is implemented.
- Income and expenses sum completed credit/debit transactions from active connections within the selected period. Transactions categorized `TRANSFER` are excluded from both to avoid counting movement between owned accounts as income or spending. Pending amounts are shown separately. The prior comparison uses an immediately preceding period of the same number of days.
- Budget spending sums completed debit transactions for the category and calendar month. `remaining` bottoms out at zero; progress reaches `NEAR_LIMIT` at 80% and `EXCEEDED` at 100%. Category overrides are included.
- Goal contributions are planning entries. They are capped at the target and do **not** move money. Suggested monthly contribution divides the amount remaining by the months until the target date, rounded up to the next paise.
- Recurring records are reminders. Advancing one computes the next weekly, monthly, quarterly, or yearly date. No payment is initiated. The mock provider does not infer all real recurring charges.
- Insights use SQL aggregation and fixed rules. They are deterministic, **not AI powered**. Recommendations appear for budgets near or over limit and reminders due within seven days. Missing transaction data yields empty results.

## Local checks

Set `DATABASE_URL`, `DATABASE_USER`, and `DATABASE_PASSWORD` locally for a disposable PostgreSQL database named `aurum_simulation`; set `AURUM_INTEGRATION_DB=true`, then run `mvn --batch-mode verify` from the backend directory. The application applies Flyway V5 on startup. Never use the production database for this test.

From the frontend directory, run `npm run typecheck`, `npm run build`, and `npm test`. Playwright starts the Firebase Auth Emulator and Vite. Real-backend tests also require the Java API on `127.0.0.1:18081` with `AURUM_FIREBASE_EMULATOR_URL=http://127.0.0.1:9099`. Emulator-only token acceptance must remain disabled in production. `.env.local` is used as already configured and should not be committed.

The mock provider, local test credentials, and deterministic insights are only for local development. A real Indian Account Aggregator integration requires legal and regulatory eligibility, FIU/provider onboarding, security review, certification, consent handling, and separate production verification. No live Setu API, bank link, transfer, or payment exists.
