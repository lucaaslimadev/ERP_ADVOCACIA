-- Chaves exclusivas desta instalação. O navegador só recebe a pública.
create table office_push_keys (
    singleton boolean primary key default true check(singleton),
    public_key text not null, private_key bytea not null
);
create table office_devices (
    endpoint text primary key,
    account_id bigint not null references accounts on delete cascade,
    last_event bigint not null,
    next_attempt timestamptz not null default now(),
    expires_at timestamptz not null default now()+interval '90 days'
);
