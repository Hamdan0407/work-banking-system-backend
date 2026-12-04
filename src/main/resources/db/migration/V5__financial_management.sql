insert into transaction_category(code,label) values
 ('DINING','Food and dining'),('GROCERIES','Groceries'),('TRANSPORT','Transport'),
 ('BILLS','Bills and utilities'),('HOUSING','Rent and housing'),('ENTERTAINMENT','Entertainment'),
 ('HEALTHCARE','Healthcare'),('EDUCATION','Education'),('TRAVEL','Travel'),
 ('INVESTMENTS','Investments'),('UNCATEGORIZED','Uncategorized')
on conflict (code) do nothing;
create table transaction_category_override (
 workspace_id uuid not null references customer_workspace(id) on delete cascade,
 transaction_id uuid not null references bank_transaction(id) on delete cascade,
 category_code varchar(40) not null references transaction_category(code),
 created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
 primary key(workspace_id,transaction_id)
);
create table monthly_budget (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id) on delete cascade,
 category_code varchar(40) not null references transaction_category(code),
 start_month date not null, limit_amount numeric(18,2) not null check(limit_amount>0),
 currency char(3) not null default 'INR', status varchar(12) not null default 'ACTIVE'
 check(status in ('ACTIVE','PAUSED','ARCHIVED')),
 created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
 check(extract(day from start_month)=1)
);
create unique index monthly_budget_one_active on monthly_budget(workspace_id,category_code,start_month) where status='ACTIVE';
create index monthly_budget_owner on monthly_budget(workspace_id,start_month);
create table savings_goal (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id) on delete cascade,
 name varchar(100) not null, description varchar(500), target_amount numeric(18,2) not null check(target_amount>0),
 currency char(3) not null default 'INR', target_date date,
 status varchar(12) not null default 'ACTIVE' check(status in ('ACTIVE','PAUSED','COMPLETE','ARCHIVED')),
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create index savings_goal_owner on savings_goal(workspace_id,status);
create table savings_contribution (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id) on delete cascade,
 goal_id uuid not null references savings_goal(id) on delete cascade,
 amount numeric(18,2) not null check(amount>0), note varchar(255),
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create index savings_contribution_owner on savings_contribution(workspace_id,goal_id);
create table recurring_reminder (
 id uuid primary key, workspace_id uuid not null references customer_workspace(id) on delete cascade,
 source_transaction_id uuid references bank_transaction(id) on delete set null,
 merchant varchar(120) not null, amount numeric(18,2) not null check(amount>0),
 currency char(3) not null default 'INR', category_code varchar(40) references transaction_category(code),
 frequency varchar(12) not null check(frequency in ('WEEKLY','MONTHLY','QUARTERLY','YEARLY')),
 next_expected_date date not null, status varchar(12) not null default 'ACTIVE'
 check(status in ('ACTIVE','PAUSED','ARCHIVED')),
 created_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
create unique index recurring_one_source on recurring_reminder(workspace_id,source_transaction_id) where source_transaction_id is not null and status='ACTIVE';
create index recurring_owner_next on recurring_reminder(workspace_id,status,next_expected_date);
