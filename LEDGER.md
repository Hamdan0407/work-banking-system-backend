# Simulated financial ledger

V11 adds a workspace-scoped double-entry ledger. It does not represent custody of externally connected bank funds. `account_balance.amount` is an externally supplied bank balance plus the local simulation adjustment; `ledger_account` records only that local adjustment. `SIMULATION_CLEARING` is a workspace-specific offset account, not real equity or a payment network balance.

On the first subsequent simulated posting for a connected account, a nonzero pre-ledger `simulation_delta` is captured as a `LEGACY_DELTA_SNAPSHOT` journal, balanced against the clearing account. This is a point-in-time opening snapshot, never a fabricated reconstruction of historical payments. Prior local transactions remain in their original tables. Accounts with no new simulated operation are intentionally not backfilled. A separate reconciliation and controlled historical migration are required before the ledger can be treated as the sole historical source.

The existing `SimulationService` transaction covers operation status, ledger posting, local balance adjustment, and transaction history. The provider locks the local balance row before posting. V11 rejects unbalanced posting and updates or deletion of posted records. Posting is internal only; `/api/v1/ledger` has read-only, Firebase-protected, workspace-scoped endpoints.

The application runtime database role needs `SELECT` on the three ledger tables and `INSERT` on all three, plus `UPDATE(status,posted_at)` on `ledger_journal`. It must not have `DELETE`, `TRUNCATE`, or general `UPDATE` on these tables. Flyway migration ownership belongs to the migration role. Apply these grants in each environment when separate runtime and migration roles are configured.

This part does not implement payment-network settlement, real bank custody, multi-currency, full reversal processing, historical reconciliation, or advanced concurrency handling.
