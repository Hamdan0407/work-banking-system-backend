alter table account_balance add column simulation_delta numeric(18,2) not null default 0;
create function preserve_simulation_balance() returns trigger language plpgsql as $$
begin
 if new.simulation_delta = old.simulation_delta then new.amount := new.amount + old.simulation_delta; end if;
 return new;
end $$;
create trigger balance_provider_refresh before update of amount on account_balance for each row execute function preserve_simulation_balance();
create table demo_recipient (
 id uuid primary key, workspace_id uuid not null references customer_workspace on delete cascade,
 label varchar(80) not null, destination uuid references connected_account on delete cascade,
 unique(workspace_id,label)
);
create table demo_operation (
 id uuid primary key, workspace_id uuid not null references customer_workspace on delete cascade,
 request_key uuid not null, kind text not null check(kind in ('PAYMENT','TRANSFER')),
 source uuid not null references connected_account on delete cascade, recipient uuid not null references demo_recipient on delete cascade,
 amount numeric(18,2) not null check(amount>0), currency char(3) not null check(currency='INR'),
 note varchar(160) not null, scenario text not null, status text not null, created_at timestamptz not null default now(),
 unique(workspace_id,request_key)
);
create index demo_operation_history on demo_operation(workspace_id,kind,created_at desc);
create table demo_operation_event(id bigserial primary key, operation_id uuid not null references demo_operation on delete cascade,
 status text not null, occurred_at timestamptz not null default now(), unique(operation_id,status));
create table demo_card(id uuid primary key,workspace_id uuid not null references customer_workspace on delete cascade,
 kind text not null check(kind in ('DEBIT','CREDIT')), last_four char(4) not null, expiry date not null, status text not null,
 spending_limit numeric(18,2) not null check(spending_limit>=0),contactless boolean not null default false,
 online boolean not null default false,international boolean not null default false);
create unique index demo_current_card on demo_card(workspace_id,kind) where status<>'REPLACED';
create table demo_card_event(id bigserial primary key, card_id uuid not null references demo_card on delete cascade,
 action text not null, occurred_at timestamptz not null default now());
create index demo_card_history on demo_card_event(card_id,id desc);create table demo_receive(account_id uuid primary key references connected_account on delete cascade,code uuid unique not null);
