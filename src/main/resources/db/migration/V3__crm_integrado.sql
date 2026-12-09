alter table leads add column area text not null default '';
alter table leads add column message text not null default '';
alter table leads add column requested_service text not null default 'Contato'
    check (requested_service in ('Contato','Atendimento','Agendamento'));
alter table leads add column owner_id bigint references accounts;
alter table leads add column client_id bigint references clients;
alter table leads add column next_contact_on date;
alter table leads add column converted_at timestamptz;
alter table leads add column consent_at timestamptz;

alter table clients add column source text not null default '';
alter table clients add column owner_id bigint references accounts;
alter table clients add column active boolean not null default true;
create index clients_email_idx on clients(lower(email));
create index clients_owner_idx on clients(owner_id);
create index leads_owner_idx on leads(owner_id, created_at desc);
create index leads_email_idx on leads(lower(email));
create index leads_client_idx on leads(client_id);

create table interactions (
    id bigint generated always as identity primary key,
    lead_id bigint references leads,
    client_id bigint references clients,
    owner_id bigint not null references accounts,
    channel text not null check (channel in ('Presencial','Telefone','WhatsApp','E-mail','Videoconferência','Consulta','Administrativo','Outro')),
    happened_at timestamptz not null,
    duration_minutes integer not null check (duration_minutes between 0 and 1440),
    subject text not null,
    description text not null,
    next_steps text not null default '',
    created_at timestamptz not null default now(),
    check (lead_id is not null or client_id is not null)
);
create index interactions_lead_idx on interactions(lead_id, happened_at desc);
create index interactions_client_idx on interactions(client_id, happened_at desc);

create table client_requests (
    id bigint generated always as identity primary key,
    client_id bigint not null references clients,
    subject text not null,
    message text not null,
    reply text not null default '',
    status text not null default 'Recebida' check (status in ('Recebida','Em atendimento','Respondida','Encerrada')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index client_requests_client_idx on client_requests(client_id, created_at desc);

create table internal_events (
    id bigint generated always as identity primary key,
    event_type text not null check(event_type in ('CONTATO_RECEBIDO','SOLICITACAO_RECEBIDA')),
    entity_id bigint not null,
    created_at timestamptz not null default now(),
    attempts int not null default 0,
    next_attempt_at timestamptz not null default now(),
    processed_at timestamptz,
    last_error text,
    unique(event_type, entity_id)
);
create index internal_events_pending_idx on internal_events(next_attempt_at,id) where processed_at is null and attempts < 5;

create table intake_tasks (
    id bigint generated always as identity primary key,
    event_id bigint not null unique references internal_events,
    lead_id bigint references leads,
    request_id bigint references client_requests,
    title text not null,
    due_on date not null,
    completed_at timestamptz,
    check ((lead_id is null) <> (request_id is null))
);
create index intake_tasks_open_idx on intake_tasks(due_on,id) where completed_at is null;
