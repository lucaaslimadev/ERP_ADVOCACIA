-- Segurança do acesso: verificação em duas etapas (TOTP), bloqueio após tentativas erradas e recuperação de senha.
alter table accounts add column totp_secret text;
alter table accounts add column totp_pending text;
alter table accounts add column totp_enabled boolean not null default false;
alter table accounts add column failed_logins integer not null default 0;
alter table accounts add column locked_until timestamptz;
alter table accounts add column last_login_at timestamptz;

create table password_resets (
    id bigint generated always as identity primary key,
    account_id bigint not null references accounts,
    token_hash text not null unique,
    expires_at timestamptz not null,
    used_at timestamptz,
    created_at timestamptz not null default now()
);
create index password_resets_account_idx on password_resets (account_id, created_at);
