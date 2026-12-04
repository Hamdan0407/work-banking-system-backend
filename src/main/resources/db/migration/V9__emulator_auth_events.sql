-- Isolated inbox for server-observed local emulator events. Unmatched attempts have no owner.
create table emulator_auth_event (
    id uuid primary key default gen_random_uuid(),
    occurred_at timestamptz not null default clock_timestamp(),
    target_hash bytea check (octet_length(target_hash) = 32),
    event_type text not null check (event_type in
        ('FAILED_SIGN_IN', 'PASSWORD_RESET_REQUEST', 'EMAIL_VERIFICATION_REQUEST')),
    outcome text not null check (outcome in ('REJECTED', 'REQUESTED')),
    check (event_type <> 'FAILED_SIGN_IN' or outcome = 'REJECTED')
);
create index emulator_auth_target_time on emulator_auth_event(target_hash, occurred_at desc);
