alter table customer_workspace add column identity_issuer varchar(255) not null default 'http://localhost:18080/realms/aurum';
alter table customer_workspace add column updated_at timestamp with time zone not null default now();
alter table customer_workspace add column onboarding_status varchar(20) not null default 'NEW';
alter table customer_workspace add column email_notifications boolean not null default true;
alter table customer_workspace drop constraint customer_workspace_identity_subject_operating_mode_key;
alter table customer_workspace add constraint customer_workspace_identity_issuer_identity_subject_operating_mode_key unique (identity_issuer, identity_subject, operating_mode);
create index customer_workspace_issuer_subject_idx on customer_workspace(identity_issuer, identity_subject);
