package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;
import java.security.Principal;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
class OfficeNotifications {
    private final Store store;
    OfficeNotifications(Store store) { this.store = store; }

    private Account user(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN","JURIDICO","FINANCEIRO");
        return a;
    }

    @org.springframework.scheduling.annotation.Scheduled(cron="0 */15 7-23 * * *",zone="America/Sao_Paulo")
    @Transactional
    void remind() {
        store.write("""
            with pending as (
                select t.id,t.title,t.kind,t.due_on,t.due_time,t.case_id from tasks t
                where t.due_on=? and t.completed_at is null and t.kind in ('Prazo','Audiência')
                and not exists(select 1 from office_events o where o.task_id=t.id and o.reminder_day=t.due_on)
                for update of t
            ), inserted as (
                insert into office_events(category,message,case_id,task_id,reminder_day)
                select 'agenda',kind || ' em ' || to_char(due_on,'DD/MM/YYYY') ||
                    coalesce(' às ' || to_char(due_time,'HH24:MI'),'') || ' • ' || title,case_id,id,due_on
                from pending on conflict do nothing returning id,case_id
            )
            insert into office_inbox(account_id,event_id)
            select u.id,e.id from inserted e join cases c on c.id=e.case_id
            join accounts u on u.enabled and (u.role='ADMIN' or (u.role='JURIDICO' and u.id in (c.owner_id,c.backup_id)))
            where not exists(select 1 from office_muted m where m.account_id=u.id and m.category='agenda')
            """,Notices.today());
    }

    @GetMapping("/summary")
    Map<String,Object> summary(Principal principal) {
        Account a = user(principal);
        return store.row("""
            select count(*) as unread,coalesce(max(id),0) as latest
            from office_visible where account_id=? and read_at is null
            """,a.id());
    }

    @GetMapping
    Map<String,Object> list(Principal principal,@RequestParam(defaultValue="0") long before,
            @RequestParam(defaultValue="false") boolean unread) {
        Account a = user(principal);
        var items = store.rows("""
            select v.id,v.category,v.message,v.created_at,v.actor,v.read_at,v.case_id,v.contract_id,
                   v.invoice_id,e2.reminder_day,v.changes::text as changes,c.title as case_title
            from office_visible v join office_events e2 on e2.id=v.id left join cases c on c.id=v.case_id
            where v.account_id=? and (?=0 or v.id<?) and (not ? or v.read_at is null)
            order by v.id desc limit 21
            """,a.id(),before,before,unread);
        return slice(items);
    }

    private Map<String,Object> slice(List<Map<String,Object>> items) {
        return Map.of("items",items.stream().limit(20).toList(),"more",items.size()>20);
    }

    @GetMapping("/history/{id}")
    Map<String,Object> history(Principal principal,@PathVariable long id,@RequestParam(defaultValue="0") long before) {
        Account a = user(principal);
        a.require("ADMIN","JURIDICO");
        store.accessibleCase(a,id);
        return slice(store.rows("""
            select e.id,e.category,e.message,e.created_at,a.name as actor,e.changes::text as changes
            from office_events e left join accounts a on a.id=e.actor_id
            join cases c on c.id=e.case_id where c.id=? and (? or ? in (c.owner_id,c.backup_id))
            and (?=0 or e.id<?) order by e.id desc limit 21
            """,id,a.is("ADMIN"),a.id(),before,before));
    }

    record Receipt(long id, boolean all) {}
    @PutMapping("/read")
    @Transactional
    void read(Principal principal,@RequestBody Receipt receipt) {
        Account a = user(principal);
        if (receipt.id()<=0) throw bad("Selecione um aviso.");
        store.write("""
            update office_inbox i set read_at=now() from office_visible v
            where v.account_id=? and i.account_id=v.account_id and i.event_id=v.id
              and i.read_at is null and (v.id=? or (? and v.id<=?))
            """,a.id(),receipt.id(),receipt.all(),receipt.id());
    }

    @GetMapping("/preferences")
    List<String> muted(Principal principal) {
        return store.sql("select category from office_muted where account_id=?",user(principal).id()).query(String.class).list();
    }

    @PutMapping("/preferences")
    @Transactional
    void preferences(Principal principal,@RequestBody Set<String> muted) {
        Account a = user(principal);
        if (!Set.of("cases","agenda","movements","documents","finance","contracts","notices").containsAll(muted))
            throw bad("Tipo de aviso inválido.");
        store.row("select id from accounts where id=? for update",a.id());
        store.write("delete from office_muted where account_id=?",a.id());
        for (String type : muted) store.write("insert into office_muted values (?,?)",a.id(),type);
    }
}
