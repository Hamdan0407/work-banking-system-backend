create table nfc_issuer_catalog (
 id uuid primary key,
 issuer_identifier varchar(40) not null unique,
 issuer_name varchar(100) not null,
 country char(2) not null,
 created_at timestamptz not null default now()
);
create table nfc_card_image_catalog (
 id uuid primary key,
 issuer_identifier varchar(40) not null references nfc_issuer_catalog(issuer_identifier),
 network varchar(20) not null,
 card_type varchar(20) not null,
 image_key varchar(120) not null,
 verified_match boolean not null default false,
 created_at timestamptz not null default now(),
 unique(issuer_identifier,network,card_type)
);
insert into nfc_issuer_catalog(id,issuer_identifier,issuer_name,country) values
 ('11111111-1111-4111-8111-111111111111','MOCK_AURUM','AURUM Demo Issuer','IN'),
 ('22222222-2222-4222-8222-222222222222','MOCK_INDIA','India Demo Issuer','IN');
insert into nfc_card_image_catalog(id,issuer_identifier,network,card_type,image_key,verified_match) values
 ('33333333-3333-4333-8333-333333333333','MOCK_AURUM','VISA','DEBIT','mock/aurum-visa-debit',true);
create table nfc_card_preview (
 id uuid primary key,
 workspace_id uuid not null references customer_workspace(id),
 issuer_identifier varchar(40) not null,
 network varchar(20) not null,
 card_type varchar(20) not null,
 technology varchar(20) not null,
 last_four char(4) not null check(last_four ~ '^[0-9]{4}$'),
 token_reference varchar(128) not null,
 secure_fingerprint bytea not null,
 nonce_fingerprint bytea not null,
 card_image_id uuid references nfc_card_image_catalog(id),
 image_match_type varchar(20) not null,
 status varchar(20) not null check(status in ('PREVIEWED','CONFIRMED','EXPIRED')),
 created_at timestamptz not null default now(),
 expires_at timestamptz not null,
 consumed_at timestamptz,
 unique(workspace_id,nonce_fingerprint),
 unique(id,workspace_id)
);
create index nfc_card_preview_owner on nfc_card_preview(workspace_id,created_at desc);
create table nfc_cards (
 id uuid primary key,
 workspace_id uuid not null references customer_workspace(id),
 issuer_name varchar(100) not null,
 issuer_identifier varchar(40) not null,
 network varchar(20) not null,
 card_type varchar(20) not null,
 country char(2) not null,
 last_four char(4) not null check(last_four ~ '^[0-9]{4}$'),
 masked_number varchar(20) not null,
 secure_fingerprint bytea not null,
 token_reference varchar(128) not null,
 card_image_id uuid references nfc_card_image_catalog(id),
 image_match_type varchar(20) not null,
 status varchar(20) not null check(status in ('ACTIVE','REMOVED','REVOKED')),
 created_at timestamptz not null default now(),
 updated_at timestamptz not null default now(),
 unique(id,workspace_id)
);
create unique index nfc_active_card_fingerprint on nfc_cards(workspace_id,secure_fingerprint) where status='ACTIVE';
create index nfc_cards_owner on nfc_cards(workspace_id,status,created_at desc);
create table nfc_card_event (
 id uuid primary key,
 workspace_id uuid not null references customer_workspace(id),
 card_id uuid,
 preview_id uuid,
 event_type varchar(32) not null check(event_type in ('PREVIEWED','CONFIRMED','REFRESHED','REMOVED','REPLAY_REJECTED')),
 occurred_at timestamptz not null default now(),
 foreign key(card_id,workspace_id) references nfc_cards(id,workspace_id),
 foreign key(preview_id,workspace_id) references nfc_card_preview(id,workspace_id)
);
create index nfc_card_event_owner on nfc_card_event(workspace_id,occurred_at desc);
