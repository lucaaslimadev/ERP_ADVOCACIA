-- Robô de intimações do DJEN (Diário de Justiça Eletrônico Nacional), busca por OAB.
create table oab_monitors (
    id bigint generated always as identity primary key,
    account_id bigint not null references accounts,
    oab_number text not null check (oab_number ~ '^[0-9]{1,7}$'),
    oab_uf text not null check (oab_uf ~ '^[A-Z]{2}$'),
    active boolean not null default true,
    synced_until date,
    last_sync_at timestamptz,
    last_error text,
    created_at timestamptz not null default now(),
    unique (oab_number, oab_uf)
);

create table court_notices (
    id bigint generated always as identity primary key,
    djen_id bigint not null unique,
    monitor_id bigint references oab_monitors,
    cnj text not null,
    case_id bigint references cases,
    court text not null default '',
    organ text not null default '',
    notice_type text not null default '',
    class_name text not null default '',
    body text not null default '',
    link text not null default '',
    parties text not null default '',
    lawyers text not null default '',
    made_available_on date not null,
    published_on date not null,
    term_starts_on date not null,
    status text not null default 'Pendente' check (status in ('Pendente', 'Tratada', 'Descartada')),
    review_task_id bigint references tasks,
    deadline_task_id bigint references tasks,
    handled_by bigint references accounts,
    handled_at timestamptz,
    handling_notes text not null default '',
    cancelled boolean not null default false,
    source text not null check (source in ('Servidor', 'Navegador')),
    created_at timestamptz not null default now()
);
create index court_notices_status_idx on court_notices (status, published_on desc);
create index court_notices_cnj_idx on court_notices (cnj);
create index court_notices_case_idx on court_notices (case_id);

-- Feriados locais/forenses editáveis. Fins de semana, feriados nacionais, os móveis (Carnaval,
-- Sexta-feira Santa, Corpus Christi) e o recesso de 20/12 a 20/01 (CPC art. 220) são calculados no código.
create table holidays (
    day date primary key,
    description text not null
);
insert into holidays (day, description)
select make_date(y, 7, 9), 'Revolução Constitucionalista (SP)' from generate_series(2025, 2030) y
union all
select make_date(y, 12, 8), 'Dia da Justiça' from generate_series(2025, 2030) y;
