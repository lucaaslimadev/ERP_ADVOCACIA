create table clients (
    id bigint generated always as identity primary key,
    name text not null,
    email text not null,
    phone text not null default '',
    created_at timestamptz not null default now()
);
create table accounts (
    id bigint generated always as identity primary key,
    name text not null,
    email text not null unique,
    password_hash text not null,
    role text not null check (role in ('ADMIN','JURIDICO','FINANCEIRO','EDITOR','CLIENTE')),
    client_id bigint unique references clients,
    enabled boolean not null default true,
    check ((role = 'CLIENTE') = (client_id is not null))
);
create table cases (
    id bigint generated always as identity primary key,
    client_id bigint not null references clients,
    owner_id bigint not null references accounts,
    title text not null,
    cnj text not null default '',
    area text not null,
    status text not null default 'Em andamento',
    notes text not null default '',
    shared boolean not null default false,
    created_at timestamptz not null default now()
);
create unique index cases_cnj_idx on cases(cnj) where cnj <> '';
create index cases_client_idx on cases(client_id);
create index cases_owner_idx on cases(owner_id);
create table updates (
    id bigint generated always as identity primary key,
    case_id bigint not null references cases,
    description text not null,
    shared boolean not null default false,
    created_at timestamptz not null default now()
);
create table tasks (
    id bigint generated always as identity primary key,
    case_id bigint not null references cases,
    title text not null,
    due_on date not null,
    kind text not null check (kind in ('Prazo','Audiência','Tarefa')),
    completed_at timestamptz
);
create table contracts (
    id bigint generated always as identity primary key,
    client_id bigint not null references clients,
    case_id bigint references cases,
    description text not null,
    total numeric(14,2) not null check(total > 0),
    created_at timestamptz not null default now()
);
create table invoices (
    id bigint generated always as identity primary key,
    contract_id bigint not null references contracts,
    installment int not null check (installment > 0),
    amount numeric(14,2) not null check(amount > 0),
    due_on date not null,
    payment_url text,
    unique(contract_id, installment)
);
create table receipts (
    id bigint generated always as identity primary key,
    invoice_id bigint not null references invoices,
    amount numeric(14,2) not null check(amount > 0),
    method text not null check (method in ('Pix','Boleto','Transferência','Dinheiro','Cartão')),
    paid_on date not null,
    reversed_at timestamptz,
    reversal_reason text,
    external_id text unique,
    created_at timestamptz not null default now()
);
create table expenses (
    id bigint generated always as identity primary key,
    description text not null,
    category text not null check(category in ('Operacional','Custa processual','Repasse')),
    amount numeric(14,2) not null check(amount > 0),
    due_on date not null,
    paid_on date
);
create table documents (
    id bigint generated always as identity primary key,
    case_id bigint not null references cases,
    name text not null,
    mime_type text not null,
    shared boolean not null default false,
    created_at timestamptz not null default now()
);
create table document_versions (
    id bigint generated always as identity primary key,
    document_id bigint not null references documents,
    version int not null,
    payload bytea not null,
    created_at timestamptz not null default now(),
    unique(document_id, version)
);
create table invites (
    id bigint generated always as identity primary key,
    client_id bigint not null references clients,
    email text not null,
    token_hash text not null unique,
    expires_at timestamptz not null,
    used_at timestamptz
);
create table articles (
    id bigint generated always as identity primary key,
    title text not null,
    slug text not null unique,
    summary text not null,
    body text not null,
    published_at timestamptz,
    updated_at timestamptz not null default now()
);
create table leads (
    id bigint generated always as identity primary key,
    external_id text unique,
    name text not null,
    email text not null,
    phone text not null,
    source text not null,
    status text not null default 'Novo',
    notes text not null default '',
    created_at timestamptz not null default now()
);
create table audit (
    id bigint generated always as identity primary key,
    account_id bigint references accounts,
    action text not null,
    entity text not null,
    entity_id bigint not null,
    created_at timestamptz not null default now()
);
create view invoice_balances as
select i.*, c.client_id, c.case_id, c.description,
       coalesce((select sum(r.amount) from receipts r where r.invoice_id=i.id and r.reversed_at is null), 0) as paid
from invoices i join contracts c on c.id=i.contract_id;
