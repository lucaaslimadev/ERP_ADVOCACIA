alter table office_events add column task_id bigint;
alter table office_events add column reminder_day date;
create unique index reminder_once on office_events(task_id,reminder_day) where reminder_day is not null;
create index tasks_reminder on tasks(due_on,id) where completed_at is null and kind in ('Prazo','Audiência');

-- O histórico permanece, mas o lembrete não deve continuar pendente depois de remarcação ou conclusão.
create function close_reminders() returns trigger language plpgsql as $$
begin
    if old.due_on is distinct from new.due_on or new.completed_at is not null
        or old.kind is distinct from new.kind then
        update office_inbox set read_at=now() where read_at is null and event_id in
            (select id from office_events where task_id=new.id and reminder_day=old.due_on);
    end if;
    return new;
end $$;
create trigger close_task_reminders after update of due_on,completed_at,kind on tasks
    for each row execute function close_reminders();
