create table ledger_account (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id),
 account_key varchar(100) not null, account_type varchar(16) not null
   check (account_type in ('ASSET','LIABILITY','EQUITY','REVENUE','EXPENSE')),
 description varchar(160) not null, currency char(3) not null check(currency='INR'),
 created_at timestamptz not null default now(),
 unique(workspace_id,account_key), unique(id,workspace_id)
);
create table ledger_journal (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id),
 business_reference varchar(160) not null, description varchar(160) not null,
 currency char(3) not null check(currency='INR'),
 status varchar(10) not null check(status in ('DRAFT','POSTED')),
 created_at timestamptz not null default now(), posted_at timestamptz,
 unique(workspace_id,business_reference), unique(id,workspace_id),
 check ((status='DRAFT' and posted_at is null) or (status='POSTED' and posted_at is not null))
);
create index ledger_journal_history on ledger_journal(workspace_id,created_at desc,id);
create table ledger_entry (
 id uuid primary key, workspace_id uuid not null,
 journal_id uuid not null, account_id uuid not null,
 direction varchar(6) not null check(direction in ('DEBIT','CREDIT')),
 amount numeric(18,2) not null check(amount>0), currency char(3) not null check(currency='INR'),
 created_at timestamptz not null default now(),
 foreign key(journal_id,workspace_id) references ledger_journal(id,workspace_id),
 foreign key(account_id,workspace_id) references ledger_account(id,workspace_id)
);
create index ledger_entry_history on ledger_entry(workspace_id,account_id,created_at desc,id);
create function protect_ledger_entry() returns trigger language plpgsql as $$
begin
 if tg_op='DELETE' then raise exception 'Ledger entries cannot be deleted'; end if;
 if tg_op='UPDATE' then raise exception 'Ledger entries cannot be edited'; end if;
 if (select status from ledger_journal where id=new.journal_id) <> 'DRAFT' then
   raise exception 'Cannot insert into a posted journal';
 end if;
 if new.currency <> (select currency from ledger_journal where id=new.journal_id) then
   raise exception 'Journal currency mismatch';
 end if;
 return new;
end $$;
create trigger ledger_entry_guard before insert or update or delete on ledger_entry
 for each row execute function protect_ledger_entry();
create function protect_ledger_journal() returns trigger language plpgsql as $$
declare entry_count integer; debit_total numeric(20,2); credit_total numeric(20,2);
begin
 if tg_op='DELETE' then raise exception 'Ledger journals cannot be deleted'; end if;
 if old.status='POSTED' or new.id<>old.id or new.workspace_id<>old.workspace_id
    or new.business_reference<>old.business_reference or new.currency<>old.currency
    or new.description<>old.description or new.created_at<>old.created_at then
    raise exception 'Ledger journal is immutable';
 end if;
 if new.status='POSTED' then
   select count(*),coalesce(sum(amount) filter(where direction='DEBIT'),0),
          coalesce(sum(amount) filter(where direction='CREDIT'),0)
     into entry_count,debit_total,credit_total from ledger_entry where journal_id=new.id;
   if entry_count<2 or debit_total<=0 or debit_total<>credit_total then
     raise exception 'Journal must contain balanced debit and credit entries';
   end if;
 end if;
 return new;
end $$;
create trigger ledger_journal_guard before update or delete on ledger_journal
 for each row execute function protect_ledger_journal();
