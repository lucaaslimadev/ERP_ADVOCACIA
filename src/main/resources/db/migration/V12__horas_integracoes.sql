-- Controle de horas, cobrança (Asaas: boleto, Pix e NFS-e), assinatura eletrônica (ZapSign) e WhatsApp oficial.

alter table accounts add column hourly_rate numeric(10,2) check (hourly_rate >= 0);

create table time_entries (
    id bigint generated always as identity primary key,
    account_id bigint not null references accounts,
    client_id bigint not null references clients,
    case_id bigint references cases,
    work_date date not null,
    minutes int check (minutes between 1 and 1440),
    started_at timestamptz,
    description text not null,
    billable boolean not null default true,
    rate numeric(10,2),
    invoice_id bigint references invoices,
    created_at timestamptz not null default now(),
    check (minutes is not null or started_at is not null)
);
-- No máximo um cronômetro rodando por pessoa.
create unique index time_entries_running_idx on time_entries (account_id) where minutes is null;
create index time_entries_date_idx on time_entries (work_date desc, id desc);
create index time_entries_client_idx on time_entries (client_id) where invoice_id is null and billable;

-- Cobrança automática
alter table clients add column asaas_customer_id text;
alter table clients add column whatsapp_optin boolean not null default false;
alter table invoices add column charge_id text unique;
alter table invoices add column charge_status text;
alter table invoices add column boleto_url text;
alter table invoices add column pix_payload text;
alter table invoices add column pix_image text;
alter table invoices add column reminded_at timestamptz;

create table fiscal_notes (
    id bigint generated always as identity primary key,
    invoice_id bigint not null references invoices,
    external_id text unique,
    status text not null,
    number text,
    pdf_url text,
    xml_url text,
    error text,
    created_by bigint references accounts,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index fiscal_notes_invoice_idx on fiscal_notes (invoice_id);

-- Assinatura eletrônica (ZapSign) de contratos e de documentos gerados pelos modelos
alter table contracts add column signed_pdf bytea;
create table esign_requests (
    id bigint generated always as identity primary key,
    external_id text unique,
    title text not null,
    contract_id bigint references contracts,
    document_id bigint references documents,
    client_id bigint not null references clients,
    status text not null default 'Enviado',
    signers jsonb not null default '[]',
    signed_at timestamptz,
    last_error text,
    created_by bigint references accounts,
    created_at timestamptz not null default now(),
    check (contract_id is not null or document_id is not null)
);
create index esign_requests_contract_idx on esign_requests (contract_id);
create index esign_requests_document_idx on esign_requests (document_id);

-- WhatsApp: fila de envio e mensagens recebidas
create table whatsapp_outbox (
    id bigint generated always as identity primary key,
    client_id bigint references clients,
    phone text not null,
    template text not null,
    params text[] not null default '{}',
    summary text not null,
    dedupe_key text unique,
    created_at timestamptz not null default now(),
    attempts int not null default 0,
    next_attempt_at timestamptz not null default now(),
    sent_at timestamptz,
    external_id text,
    last_error text
);
create index whatsapp_outbox_pending_idx on whatsapp_outbox (next_attempt_at, id) where sent_at is null and attempts < 6;

create table whatsapp_inbound (
    id bigint generated always as identity primary key,
    external_id text unique not null,
    phone text not null,
    sender_name text not null default '',
    body text not null,
    client_id bigint references clients,
    request_id bigint,
    lead_id bigint,
    received_at timestamptz not null default now()
);

-- A visão de saldos lista as colunas de invoices; recria para incluir as novas.
drop view invoice_balances;
create view invoice_balances as
select i.*, c.client_id, c.case_id, c.description,
       coalesce((select sum(r.amount) from receipts r where r.invoice_id=i.id and r.reversed_at is null), 0) as paid
from invoices i join contracts c on c.id=i.contract_id;
