-- Andamentos automáticos pela API pública do DataJud (CNJ), consultados pelo número CNJ do processo.
alter table cases add column court_class text not null default '';
alter table cases add column court_organ text not null default '';
alter table cases add column datajud_checked_at timestamptz;
alter table cases add column datajud_updated_at timestamptz;
alter table cases add column datajud_error text;

create table case_movements (
    id bigint generated always as identity primary key,
    case_id bigint not null references cases,
    code integer not null,
    name text not null,
    complement text not null default '',
    instance text not null default '',
    happened_at timestamptz not null,
    created_at timestamptz not null default now(),
    unique (case_id, happened_at, code, name)
);
create index case_movements_case_idx on case_movements (case_id, happened_at desc);
create index case_movements_new_idx on case_movements (created_at desc);
