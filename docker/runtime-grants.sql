-- Run as migration owner after Flyway, with a dedicated aurum_runtime login already created.
-- Reapply after every migration that creates tables or sequences.
grant usage on schema public to aurum_runtime;
grant select on all tables in schema public to aurum_runtime;
grant insert on table customer_workspace, audit_event, bank_link_session, bank_connection,
 connected_account, account_balance, bank_transaction, transaction_category_override,
 monthly_budget, savings_goal, savings_contribution, recurring_reminder,
 demo_recipient, demo_operation, demo_operation_event, demo_card, demo_card_event,
 demo_receive, workspace_finding, assistant_quota to aurum_runtime;
grant insert on table nfc_card_preview, nfc_cards, nfc_card_event to aurum_runtime;
grant insert on table ledger_account, ledger_journal, ledger_entry to aurum_runtime;
grant update on table customer_workspace, bank_link_session, bank_connection,
 connected_account, account_balance, bank_transaction, transaction_category_override,
 monthly_budget, savings_goal, recurring_reminder, demo_operation, demo_card,
 demo_receive, workspace_finding, assistant_quota to aurum_runtime;
grant update on table nfc_card_preview, nfc_cards to aurum_runtime;
grant update(status,posted_at) on table ledger_journal to aurum_runtime;
grant delete on table savings_contribution to aurum_runtime;
grant usage, select on all sequences in schema public to aurum_runtime;
grant execute on function record_safe_event(uuid,text,text,uuid,text,text) to aurum_runtime;
-- Trigger functions execute through their triggers and are never public API calls.
