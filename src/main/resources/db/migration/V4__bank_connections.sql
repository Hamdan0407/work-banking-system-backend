create table bank_connection (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id) on delete cascade,
 provider varchar(40) not null, institution_id varchar(80) not null,
 institution_name varchar(120) not null, status varchar(24) not null,
 consent_expires_at timestamptz, last_synced_at timestamptz,
 sync_status varchar(24) not null default 'NEVER',
 created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
 unique(workspace_id, provider, institution_id)
);
create index bank_connection_owner_idx on bank_connection(workspace_id, status);
create table bank_link_session (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id) on delete cascade,
 provider varchar(40) not null, institution_id varchar(80) not null,
 status varchar(24) not null, expires_at timestamptz not null,
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create index bank_link_session_owner_idx on bank_link_session(workspace_id, expires_at);
create table connected_account (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id) on delete cascade,
 connection_id uuid not null references bank_connection(id) on delete cascade,
 provider_account_id varchar(100) not null, name varchar(120) not null,
 account_type varchar(40) not null, currency char(3) not null,
 account_mask varchar(8), created_at timestamptz not null default now(),
 updated_at timestamptz not null default now(),
 unique(workspace_id, connection_id, provider_account_id)
);
create index connected_account_owner_idx on connected_account(workspace_id, connection_id);
create table account_balance (
 account_id uuid primary key references connected_account(id) on delete cascade,
 workspace_id uuid not null references customer_workspace(id) on delete cascade,
 amount numeric(18,2) not null, currency char(3) not null,
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create index account_balance_owner_idx on account_balance(workspace_id);
create table transaction_category (
 code varchar(40) primary key, label varchar(80) not null,
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
insert into transaction_category(code,label) values ('INCOME','Income'),('FOOD','Food'),('SHOPPING','Shopping'),('TRANSFER','Transfer'),('OTHER','Other');
create table bank_transaction (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id) on delete cascade,
 account_id uuid not null references connected_account(id) on delete cascade,
 provider varchar(40) not null, provider_transaction_id varchar(100) not null,
 amount numeric(18,2) not null, currency char(3) not null,
 direction varchar(8) not null, merchant varchar(120), description varchar(255) not null,
 transaction_date date not null, pending boolean not null,
 category_code varchar(40) references transaction_category(code),
 created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
 unique(workspace_id, provider, account_id, provider_transaction_id)
);
create index bank_transaction_owner_date_idx on bank_transaction(workspace_id, transaction_date desc, id);
create index bank_transaction_account_idx on bank_transaction(workspace_id, account_id);
