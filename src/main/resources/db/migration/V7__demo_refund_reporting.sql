-- Spending reports restate the original period after a full simulated refund.
-- Keep both immutable postings visible in the transaction list.
create view reportable_bank_transaction as
 select t.* from bank_transaction t
 where t.provider <> 'LOCAL_SIMULATION' or not exists (
   select 1 from demo_operation o where o.workspace_id=t.workspace_id and o.source=t.account_id
     and o.kind='PAYMENT' and o.status='REFUNDED'
     and t.provider_transaction_id in (o.id::text||':DEBIT',o.id::text||':CREDIT')
 );