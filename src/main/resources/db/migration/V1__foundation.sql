create table customer_workspace (
    id uuid primary key,
    identity_subject varchar(255) not null,
    operating_mode varchar(16) not null,
    display_name varchar(255) not null,
    created_at timestamp with time zone not null,
    unique (identity_subject, operating_mode)
);
create table audit_event (
    id uuid primary key,
    workspace_id uuid references customer_workspace(id),
    operating_mode varchar(16) not null,
    event_type varchar(100) not null,
    occurred_at timestamp with time zone not null,
    correlation_id varchar(100),
    details varchar(500)
);
create index audit_event_workspace_time on audit_event(workspace_id, occurred_at);
