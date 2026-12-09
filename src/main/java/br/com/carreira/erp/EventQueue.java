package br.com.carreira.erp;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class EventQueue {
    private static final Logger LOG = Logger.getLogger(EventQueue.class.getName());
    private final Store store;
    private final TransactionTemplate transaction;

    EventQueue(Store store, PlatformTransactionManager manager) {
        this.store = store;
        this.transaction = new TransactionTemplate(manager);
    }

    void publish(String type, long entity) {
        store.write("""
            insert into internal_events(event_type,entity_id) values(?,?) on conflict(event_type,entity_id) do nothing
            """, type, entity);
    }

    @Scheduled(fixedDelayString = "${INTERNAL_QUEUE_DELAY_MS:2500}")
    void process() {
        List<Long> pending = store.sql("""
            select id from internal_events where processed_at is null and attempts < 5 and next_attempt_at <= now()
            order by next_attempt_at,id limit 30
            """).query(Long.class).list();
        for (long id : pending) {
            try {
                transaction.executeWithoutResult(status -> createTask(id));
            } catch (RuntimeException error) {
                LOG.log(Level.WARNING, "Falha em evento interno " + id, error);
                transaction.executeWithoutResult(status -> store.write("""
                    update internal_events set attempts=attempts+1,
                        next_attempt_at=now()+interval '1 minute' * (attempts+1),last_error=?
                    where id=? and processed_at is null and next_attempt_at<=now()
                    """, error.getClass().getSimpleName(), id));
            }
        }
    }

    private void createTask(long id) {
        var selected = store.rows("""
            select event_type,entity_id from internal_events
            where id=? and processed_at is null and attempts < 5 and next_attempt_at<=now()
            for update skip locked
            """, id);
        if (selected.isEmpty()) return;
        var event = selected.getFirst();
        long entity = ((Number) event.get("entity_id")).longValue();
        if ("CONTATO_RECEBIDO".equals(event.get("event_type"))) {
            store.row("select id from leads where id=? for update", entity);
            store.write("""
                insert into intake_tasks(event_id,lead_id,title,due_on,completed_at)
                select ?,id,'Fazer a triagem do novo contato',(now() at time zone 'America/Sao_Paulo')::date+1,converted_at
                from leads where id=? on conflict(event_id) do nothing
                """, id, entity);
        } else {
            store.row("select id from client_requests where id=? for update", entity);
            store.write("""
                insert into intake_tasks(event_id,request_id,title,due_on,completed_at)
                select ?,id,'Atender solicitação do portal',(now() at time zone 'America/Sao_Paulo')::date+1,
                    case when status in ('Respondida','Encerrada') then updated_at end
                from client_requests where id=? on conflict(event_id) do nothing
                """, id, entity);
        }
        store.write("update internal_events set processed_at=now(), attempts=attempts+1,last_error=null where id=?", id);
    }
}
