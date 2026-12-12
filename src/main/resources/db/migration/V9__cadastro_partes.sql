-- Cadastro completo do cliente (dados para procuração e contrato), partes do processo e pesquisa de conflito de interesses.
alter table clients add column person_type text not null default 'PF' check (person_type in ('PF', 'PJ'));
alter table clients add column document text not null default '' check (document ~ '^([0-9]{11}|[0-9]{14})?$');
alter table clients add column rg text not null default '';
alter table clients add column birth_date date;
alter table clients add column nationality text not null default '';
alter table clients add column marital_status text not null default '';
alter table clients add column profession text not null default '';
alter table clients add column representative text not null default '';
alter table clients add column address_zip text not null default '';
alter table clients add column address_street text not null default '';
alter table clients add column address_number text not null default '';
alter table clients add column address_complement text not null default '';
alter table clients add column address_district text not null default '';
alter table clients add column address_city text not null default '';
alter table clients add column address_state text not null default '';
alter table clients add column notes text not null default '';
create unique index clients_document_idx on clients (document) where document <> '';

create table case_parties (
    id bigint generated always as identity primary key,
    case_id bigint not null references cases,
    name text not null,
    document text not null default '' check (document ~ '^([0-9]{11}|[0-9]{14})?$'),
    kind text not null check (kind in ('Parte contrária', 'Terceiro interessado', 'Litisconsorte', 'Testemunha', 'Outro')),
    lawyer text not null default '',
    created_at timestamptz not null default now()
);
create index case_parties_case_idx on case_parties (case_id);
create index case_parties_document_idx on case_parties (document) where document <> '';

-- Comparação de nomes sem acento e sem diferença de maiúsculas.
create function plain_name(value text) returns text language sql immutable parallel safe as $$
    select regexp_replace(translate(lower(coalesce(value, '')),
        'áàâãäéèêëíìîïóòôõöúùûüçñ', 'aaaaaeeeeiiiiooooouuuucn'), '\s+', ' ', 'g')
$$;
create index clients_plain_name_idx on clients (plain_name(name));
create index case_parties_plain_name_idx on case_parties (plain_name(name));
