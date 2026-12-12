-- Avisos push para o cliente do portal: andamento ou documento compartilhado, resposta do escritório e parcela perto do vencimento.
-- O push vai sem conteúdo; o portal mostra o detalhe só depois do login.
create table client_events (
    id bigint generated always as identity primary key,
    client_id bigint not null references clients on delete cascade,
    case_id bigint references cases on delete cascade,
    kind text not null check (kind in ('andamento','documento','resposta','parcela')),
    ref_id bigint not null,
    created_at timestamptz not null default clock_timestamp(),
    unique (kind, ref_id)
);
create index client_events_client on client_events(client_id, id desc);

create function client_event_shared() returns trigger language plpgsql as $$
begin
  if new.shared and (tg_op = 'INSERT' or not old.shared) then
    insert into client_events(client_id, case_id, kind, ref_id)
    select c.client_id, c.id, tg_argv[0], new.id from cases c where c.id = new.case_id
    on conflict (kind, ref_id) do nothing;
  end if;
  return new;
end $$;
create trigger client_event_update after insert or update of shared on updates
    for each row execute function client_event_shared('andamento');
create trigger client_event_document after insert or update of shared on documents
    for each row execute function client_event_shared('documento');

create function client_event_reply() returns trigger language plpgsql as $$
begin
  if new.status = 'Respondida' and old.status is distinct from 'Respondida' then
    insert into client_events(client_id, kind, ref_id) values (new.client_id, 'resposta', new.id)
    on conflict (kind, ref_id) do update set created_at = clock_timestamp();
  end if;
  return new;
end $$;
create trigger client_event_request after update of status on client_requests
    for each row execute function client_event_reply();
