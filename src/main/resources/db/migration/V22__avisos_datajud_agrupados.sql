-- Avisos do DataJud agrupados por processo (antes: um aviso por movimentação).
create or replace function office_event() returns trigger language plpgsql as $$
declare
    actor bigint := nullif(current_setting('erp.actor',true),'')::bigint;
    cat text;
    msg text;
    cid bigint;
    contract bigint;
    invoice bigint;
    monitor bigint;
    eid bigint;
    total int;
    fields text[];
    field text;
    previous jsonb;
    current_data jsonb;
    changeset jsonb := '{}';
begin
    case tg_table_name
    when 'cases' then
        cid := new.id;
        cat := 'cases';
        msg := 'Processo cadastrado';
        if tg_op='UPDATE' then
            fields := array['title','cnj','area','status','shared','owner_id','backup_id','notes'];
            msg := case when old.owner_id<>new.owner_id then 'Processo transferido'
                when old.backup_id is distinct from new.backup_id then 'Substituição alterada'
                else 'Processo alterado' end;
        end if;
    when 'tasks' then
        cid := new.case_id;
        cat := 'agenda';
        msg := new.kind || ' • ' || new.title || ' • ' || to_char(new.due_on,'DD/MM/YYYY');
        if tg_op='UPDATE' then
            fields := array['title','due_on','due_time','kind','location','completed_at'];
            msg := case when old.completed_at is distinct from new.completed_at
                then case when new.completed_at is null then 'Reabertura' else 'Conclusão' end
                else 'Alteração' end || ' • ' || msg;
        else msg := 'Novo compromisso • ' || msg;
        end if;
    when 'updates' then
        cid := new.case_id; cat := 'movements'; msg := 'Andamento registrado';
    when 'case_movements' then
        cid := new.case_id; cat := 'movements'; msg := 'Movimentação do tribunal • ' || coalesce(new.name,'DataJud');
        -- Uma consulta ao DataJud traz várias movimentações: junta tudo em um só aviso por processo.
        select e.id, case when e.message ~ '^[0-9]+ movimentações' then split_part(e.message,' ',1)::int else 1 end
          into eid, total
          from office_events e
         where e.case_id=cid and e.category='movements' and e.actor_id is null
           and e.created_at > clock_timestamp() - interval '15 minutes'
           and (e.message like 'Movimentação do tribunal%' or e.message ~ '^[0-9]+ movimentações novas do tribunal')
         order by e.id desc limit 1;
        if eid is not null then
            update office_events set message = (total + 1) || ' movimentações novas do tribunal • última: ' || coalesce(new.name,'DataJud')
             where id=eid;
            update office_inbox set read_at=null where event_id=eid;
            return new;
        end if;
    when 'court_notices' then
        cid := new.case_id; monitor := new.monitor_id; cat := 'notices';
        msg := case when new.cancelled then 'Intimação cancelada'
            when new.disputed_at is not null then 'Conferir divergência no DJEN'
            when tg_op='INSERT' then 'Nova intimação' else 'Intimação • ' || new.status end;
        if tg_op='UPDATE' then fields := array['case_id','cancelled','status','disputed_at']; end if;
    when 'document_versions' then
        select d.case_id, d.name into cid,msg from documents d where d.id=new.document_id;
        cat := 'documents';
        msg := case when new.version=1 then 'Novo documento' else 'Nova versão' end || ' • ' || msg;
    when 'receipts' then
        invoice := new.invoice_id; cat := 'finance';
        select contract_id into contract from invoices where id=invoice;
        msg := case when new.reversed_at is null then 'Pagamento recebido' else 'Pagamento estornado' end
            || ' • R$ ' || replace(new.amount::text,'.',',') || ' • Parcela #' || invoice;
        if tg_op='UPDATE' then fields := array['reversed_at']; end if;
    when 'contracts' then
        contract := new.id; cat := 'contracts';
        msg := 'Contrato #' || new.id || ' • ' || new.status;
        if tg_op='UPDATE' then
            if old.status is not distinct from new.status then return new; end if;
            changeset := jsonb_build_object('status',jsonb_build_array(old.status,new.status));
        end if;
    end case;
    if fields is not null then
        previous := to_jsonb(old);
        current_data := to_jsonb(new);
        foreach field in array fields loop
            if previous->field is distinct from current_data->field then
                -- Não duplicar anotações privadas ou links de audiência.
                changeset := changeset || jsonb_build_object(field,case when field in ('notes','location')
                    then 'true'::jsonb else jsonb_build_array(previous->field,current_data->field) end);
            end if;
        end loop;
        if changeset='{}'::jsonb then return new; end if;
    end if;
    insert into office_events(actor_id,category,message,case_id,contract_id,invoice_id,monitor_id,changes)
    values(actor,cat,msg,cid,contract,invoice,monitor,changeset) returning id into eid;
    insert into office_inbox(account_id,event_id)
    select u.id,eid from accounts u
    where u.enabled and u.id is distinct from actor
      and (u.role='ADMIN' or (u.role='FINANCEIRO' and cat in ('contracts','finance'))
        or (u.role='JURIDICO' and (exists(select 1 from cases c where c.id=cid and u.id in (c.owner_id,c.backup_id))
           or (cid is null and exists(select 1 from oab_monitors m where m.id=monitor and m.account_id=u.id)))))
      and not exists(select 1 from office_muted p where p.account_id=u.id and p.category=cat);
    return new;
end $$;
