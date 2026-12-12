-- E-mail do escritório: fila de envio (avisos, resumo diário, recuperação de senha) e leitura da caixa de entrada.
create table mail_outbox (
    id bigint generated always as identity primary key,
    recipient text not null,
    subject text not null,
    body text not null,
    created_at timestamptz not null default now(),
    attempts int not null default 0,
    next_attempt_at timestamptz not null default now(),
    sent_at timestamptz,
    last_error text
);
create index mail_outbox_pending_idx on mail_outbox (next_attempt_at, id) where sent_at is null and attempts < 6;

create table mailbox_state (
    id integer primary key check (id = 1),
    uid_validity bigint,
    last_uid bigint,
    last_check_at timestamptz,
    last_error text
);
insert into mailbox_state (id) values (1);

create table inbound_emails (
    id bigint generated always as identity primary key,
    message_key text not null,
    cnj text not null,
    case_id bigint references cases,
    sender text not null default '',
    subject text not null default '',
    snippet text not null default '',
    received_at timestamptz not null,
    task_id bigint references tasks,
    created_at timestamptz not null default now(),
    unique (message_key, cnj)
);
create index inbound_emails_case_idx on inbound_emails (case_id, received_at desc);
create index inbound_emails_recent_idx on inbound_emails (created_at desc);

alter table accounts add column notify_email boolean not null default true;

-- Agenda: horário e local dos compromissos (audiências).
alter table tasks add column due_time time;
alter table tasks add column location text not null default '';
