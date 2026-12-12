package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Operations {
    private final Store store;

    private final Notices notices;
    private final Alerts alerts;

    Operations(Store store, Notices notices, Alerts alerts) {
        this.notices = notices;
        this.alerts = alerts;
        this.store = store;
    }

    @GetMapping("/work")
    Map<String, Object> work(Principal principal,
            @RequestParam(defaultValue="home") String view,
            @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="") String q,
            @RequestParam(defaultValue="false") boolean pending,
            @RequestParam(required=false) LocalDate start,
            @RequestParam(required=false) Long invoiceId,
            @RequestParam(required=false) Long contractId,
            @RequestParam(required=false) LocalDate due,
            @RequestParam(defaultValue="false") boolean mine) {
        if (page < 1 || page > 1000000 || q.length() > 150) throw bad("Filtro inválido.");
        int offset = (page - 1) * 50;
        String term = q.strip();
        boolean home = view.equals("home");
        boolean calendar = view.equals("agenda") && start != null;
        LocalDate first = calendar ? start : LocalDate.of(2000, 1, 1);
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO", "FINANCEIRO");
        boolean legal = a.is("ADMIN", "JURIDICO");
        boolean finance = a.is("ADMIN", "FINANCEIRO");
        boolean admin = a.is("ADMIN");
        // "Só os meus": o administrador também pode ver apenas os processos em que é responsável ou substituto.
        boolean everyone = admin && !mine;
        LocalDate todayBr = LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo"));
        List<Map<String, Object>> cases = legal && view.equals("cases") ? store.rows("""
            select c.id,c.title,c.cnj,c.area,c.status,c.shared,p.name as client,a.name as owner from cases c
            join clients p on p.id=c.client_id join accounts a on a.id=c.owner_id
            where (? or ?=any(array[c.owner_id,c.backup_id]))
            and (strpos(sem_acento(concat_ws(' ',c.title,c.cnj,p.name)),sem_acento(?))>0
              or strpos(regexp_replace(c.cnj,'[^0-9]','','g'),?)>0)
            order by c.id desc limit 51 offset ?
            """, admin,a.id(),term,term,offset) : List.of();
        // Visão geral: até 5 vencidos (últimos 30 dias) e até 7 de hoje em diante, para os vencidos não esconderem o dia.
        List<Map<String, Object>> tasks = legal && home ? store.rows("""
            select * from (select t.*,c.title as case_title,null as completed_by_name,
                row_number() over (partition by t.due_on < ? order by t.due_on, t.due_time nulls last, t.id) as rn
              from tasks t join cases c on c.id=t.case_id
              where (? or ?=any(array[c.owner_id,c.backup_id])) and t.completed_at is null and t.due_on >= ?) x
            where rn <= case when due_on < ? then 5 else 7 end
            order by due_on, due_time nulls last, id
            """,todayBr,everyone,a.id(),todayBr.minusDays(30),todayBr)
            : legal && view.equals("agenda") ? store.rows("""
            select t.*,c.title as case_title,u.name as completed_by_name from tasks t join cases c on c.id=t.case_id
            left join accounts u on u.id=t.completed_by
            where (? or ?=any(array[c.owner_id,c.backup_id]))
              and (not ? or t.completed_at is null)
              and (not ? or t.due_on >= ?)
              and (not ? or (t.due_on >= ? and t.due_on < ?))
              and strpos(sem_acento(concat_ws(' ',t.title,c.title,c.cnj)),sem_acento(?))>0
            order by t.completed_at nulls first, t.due_on, t.due_time nulls last, t.id
            limit ? offset ?
            """,everyone,a.id(),home || pending,home,todayBr.minusDays(30),calendar,first,first.plusDays(42),term,
            calendar ? null : Integer.valueOf(home ? 6 : 51),home || calendar ? 0 : offset) : List.of();
        Map<String, Object> work = new java.util.LinkedHashMap<>(Map.of(
            "clients", view.equals("clients") ? store.rows("""
                select c.id,c.name,c.document,c.email,c.phone,
                  exists(select 1 from accounts a where a.client_id=c.id and a.enabled) as portal_active
                from clients c where (? or c.owner_id=? or exists(select 1 from cases g where g.client_id=c.id and ?=any(array[g.owner_id,g.backup_id])))
                and (strpos(sem_acento(concat_ws(' ',c.name,c.document,c.email,c.phone)),sem_acento(?))>0
                    or (? <> '' and strpos(c.document,?)>0))
                order by c.name,c.id limit 51 offset ?
                """,finance,a.id(),a.id(),term,term.replaceAll("[^0-9]",""),term.replaceAll("[^0-9]",""),offset) : List.of(),
            "cases", cases, "tasks", tasks,
            "invoices", finance && view.equals("finance") ? store.rows("""
                select b.*, p.name as client from invoice_balances b join clients p on p.id=b.client_id
                where (cast(? as bigint) is null or b.id=?) and (not ? or b.amount>b.paid) and strpos(sem_acento(concat_ws(' ',p.name,b.description)),sem_acento(?))>0
                  and (cast(? as date) is null or b.due_on<=?)
                order by b.due_on,b.id limit 51 offset ?
                """,invoiceId,invoiceId,pending,term,due,due,offset) : List.of(),
            "expenses", finance && (view.equals("finance") || (home && !legal)) ? store.rows(
                home ? "select * from expenses where paid_on is null order by due_on,id limit 6"
                     : "select * from expenses order by due_on,id") : List.of(),
             "leads", legal && view.equals("leads") ? store.rows("""
                select l.*,u.name as owner,t.due_on as intake_due from leads l
                left join accounts u on u.id=l.owner_id
                left join intake_tasks t on t.lead_id=l.id and t.completed_at is null
                where (? or l.owner_id=?) order by l.created_at desc
                """, admin,a.id()) : List.of(),
            "support", legal && view.equals("support") ? store.rows("""
                select r.*,c.name as client,t.due_on as intake_due,
                       (select w.received_at from whatsapp_inbound w where w.request_id=r.id order by w.id desc limit 1) as whatsapp_at
                from client_requests r
                join clients c on c.id=r.client_id
                left join intake_tasks t on t.request_id=r.id and t.completed_at is null
                where (? or c.owner_id=? or exists(select 1 from cases ca where ca.client_id=c.id and ?=any(array[ca.owner_id,ca.backup_id])))
                order by r.created_at desc
                """, admin,a.id(),a.id()) : List.of(),
            "team", admin ? store.rows("""
                select id,name,email,role,enabled,totp_enabled,locked_until>now() as locked,last_login_at,hourly_rate from accounts where role<>'CLIENTE' order by name
                """) : List.of(),
            "audit", admin && view.equals("team") ? store.rows("""
                select l.*, a.name as actor from audit l left join accounts a on a.id=l.account_id
                order by l.id desc limit 100
                """) : List.of()));
        work.put("pending_notices", legal ? store.sql("""
            select count(*) from court_notices n
            left join oab_monitors m on m.id=n.monitor_id left join cases c on c.id=n.case_id
            where n.status='Pendente' and (? or m.account_id=? or ?=any(array[c.owner_id,c.backup_id]))
            """, admin, a.id(), a.id()).query(Long.class).single() : 0L);
        work.put("alerts", legal ? alerts.forAccount(a.id(), admin) : List.of());
        work.put("running_timer", legal ? store.rows("""
            select t.id,t.started_at,t.description,c.name as client,k.title as case_title from time_entries t
            join clients c on c.id=t.client_id left join cases k on k.id=t.case_id where t.account_id=? and t.minutes is null
            """, a.id()).stream().findFirst().orElse(null) : null);
        work.put("contracts", finance && view.equals("contracts") ? store.rows("""
            select c.id,c.client_id,c.case_id,c.description,c.total,c.created_at,c.status,c.first_due,c.installment_count,c.signed_on,
                   c.signature_reference,c.activated_at,c.portal_visible,c.signed_pdf is not null as has_signed_pdf, p.name as client
            from contracts c join clients p on p.id=c.client_id
            where (cast(? as bigint) is null or c.id=?) and strpos(sem_acento(concat_ws(' ',p.name,c.description,c.id)),sem_acento(?))>0
            order by c.id desc limit 51 offset ?
            """,contractId,contractId,term,offset) : List.of());
        if (home && legal) {
            work.put("activeCases",store.sql("select count(*) from cases where status='Em andamento' and (? or ?=any(array[owner_id,backup_id]))",
                everyone,a.id()).query(Long.class).single());
            // Contagens do resumo da Visão geral ("você tem N vencidos e N para hoje").
            var dueCounts = store.row("""
                select count(*) as open, count(*) filter (where t.due_on < ?) as overdue, count(*) filter (where t.due_on = ?) as today,
                       count(*) filter (where t.due_on < ?) as old_overdue
                from tasks t join cases c on c.id=t.case_id
                where t.completed_at is null and (? or ?=any(array[c.owner_id,c.backup_id]))
                """,todayBr,todayBr,todayBr.minusDays(30),everyone,a.id());
            work.put("openTasks",dueCounts.get("open"));
            work.put("overdueTasks",dueCounts.get("overdue"));
            work.put("todayTasks",dueCounts.get("today"));
            work.put("oldOverdueTasks",dueCounts.get("old_overdue"));
        }
        if (home && !legal) work.put("clientCount",store.sql("select count(*) from clients").query(Long.class).single());
        if (finance && (home || view.equals("finance"))) work.put("totals",store.row("""
            select coalesce(sum(amount),0) as total,coalesce(sum(paid),0) as paid,
              (select coalesce(sum(amount),0) from expenses where paid_on is not null) as spent
            from invoice_balances
            """));
        String list = switch (view) {
            case "cases", "clients", "contracts" -> view;
            case "finance" -> "invoices";
            case "agenda" -> calendar ? null : "tasks";
            default -> null;
        };
        if (list != null && work.get(list) instanceof List<?> rows) {
            work.put("hasNext",rows.size() > 50);
            if (rows.size() > 50) work.put(list,rows.subList(0,50));
        }
        return work;
    }

    @GetMapping("/work/options")
    Map<String,Object> options(Principal principal, @RequestParam(required=false) Long clientId) {
        Account a = store.account(principal.getName());
        a.require("ADMIN","JURIDICO","FINANCEIRO");
        boolean finance = a.is("ADMIN","FINANCEIRO");
        if (clientId != null) return Map.of("contracts",finance ? store.rows(
            "select id,description,total from contracts where client_id=? order by id desc",clientId) : List.of());
        return Map.of("clients",store.rows("""
            select c.id,c.name from clients c where (? or c.owner_id=? or exists(
                select 1 from cases g where g.client_id=c.id and ?=any(array[g.owner_id,g.backup_id])))
            order by c.name,c.id
            """,finance,a.id(),a.id()),
            "cases",a.is("ADMIN","JURIDICO") ? store.rows("""
                select id,title,cnj,client_id from cases where (? or ?=any(array[owner_id,backup_id])) order by id desc
                """,a.is("ADMIN"),a.id()) : List.of());
    }

    private static void checkRevision(Long expected, Map<String,Object> row) {
        if (expected != null && expected != ((Number) row.get("revision")).longValue())
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
                "Este registro foi alterado por outra pessoa ou aba. Copie suas alterações e atualize a tela antes de editar novamente.");
    }

    record CaseInput(long clientId, Long ownerId, String title, String cnj, String area, String notes, boolean shared, String status, Long revision) {}

    @PostMapping("/cases")
    @Transactional
    Map<String, Long> createCase(Principal principal, @RequestBody CaseInput input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        long owner = a.is("ADMIN") && input.ownerId() != null ? input.ownerId() : a.id();
        if (!a.is("ADMIN")) {
            store.row("""
                select c.id from clients c where c.id=? and (c.owner_id=? or
                    exists(select 1 from cases ca where ca.client_id=c.id and ?=any(array[ca.owner_id,ca.backup_id])))
                """, input.clientId(), a.id(), a.id());
        }
        store.row("select id from accounts where id=? and enabled and role in ('ADMIN','JURIDICO')", owner);
        String number = cnj(input.cnj());
        // Duplo envio (dois cliques, duas abas): com o cliente travado, um processo idêntico criado há instantes
        // é devolvido em vez de duplicado (auditoria A-10). Com CNJ, o índice único já impede.
        store.row("select id from clients where id=? for update", input.clientId());
        var twin = store.rows("""
            select id from cases where client_id=? and owner_id=? and title=? and cnj=? and created_at > now() - interval '15 seconds'
            """, input.clientId(), owner, required(input.title(), 180), number);
        if (!twin.isEmpty()) return Map.of("id", ((Number) twin.getFirst().get("id")).longValue());
        long id = store.insert("""
            insert into cases(client_id,owner_id,title,cnj,area,notes,shared) values(?,?,?,?,?,?,?)
            """, input.clientId(), owner, required(input.title(), 180), number,
            required(input.area(), 60), optional(input.notes(), 6000), input.shared());
        store.audit(a, "Processo cadastrado", "Processo", id);
        notices.attachPending(id, number, a);
        return Map.of("id", id);
    }

    @PutMapping("/cases/{id}")
    @Transactional
    void editCase(Principal principal, @PathVariable long id, @RequestBody CaseInput input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        var locked = store.row("select revision from cases where id=? for update",id);
        store.accessibleCase(a,id);
        checkRevision(input.revision(),locked);
        String number = cnj(input.cnj());
        store.write("update cases set title=?,cnj=?,area=?,notes=?,shared=?,status=? where id=?",
            required(input.title(), 180), number, required(input.area(), 60),
            optional(input.notes(), 6000), input.shared(), choice(input.status(), "Em andamento", "Suspenso", "Encerrado"), id);
        store.audit(a, "Processo atualizado", "Processo", id);
        notices.attachPending(id, number, a);
        if (input.ownerId() != null && a.is("ADMIN")) changeOwner(a, id, input.ownerId());
    }

    record Owner(Long ownerId) {}

    /** ADMIN troca o responsável: o novo dono passa a ver o processo, os prazos e as intimações (A-02). */
    @PutMapping("/cases/{id}/responsavel")
    @Transactional
    void transfer(Principal principal, @PathVariable long id, @RequestBody Owner input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        if (input.ownerId() == null) throw bad("Selecione o novo responsável.");
        changeOwner(a, id, input.ownerId());
    }

    record Backup(Long backupId, Long revision) {}

    /** Substituto do processo (férias, licença, audiência simultânea): o ADMIN ou o responsável define (A-03). */
    @PutMapping("/cases/{id}/substituto")
    @Transactional
    void backup(Principal principal, @PathVariable long id, @RequestBody Backup input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        Map<String, Object> c = store.row("select owner_id,revision from cases where id=? and (? or owner_id=?) for update", id, a.is("ADMIN"), a.id());
        checkRevision(input.revision(),c);
        if (input.backupId() != null) {
            if (input.backupId() == ((Number) c.get("owner_id")).longValue()) throw bad("O substituto precisa ser outra pessoa.");
            store.row("select id from accounts where id=? and enabled and role in ('ADMIN','JURIDICO')", input.backupId());
        }
        store.write("update cases set backup_id=? where id=?", input.backupId(), id);
        store.audit(a, input.backupId() == null ? "Substituto do processo removido" : "Substituto do processo definido", "Processo", id);
    }

    private void changeOwner(Account a, long caseId, long ownerId) {
        store.row("select id from accounts where id=? and enabled and role in ('ADMIN','JURIDICO')", ownerId);
        if (store.write("""
                update cases set owner_id=?, backup_id=case when backup_id=? then null else backup_id end where id=? and owner_id<>?
                """, ownerId, ownerId, caseId, ownerId) == 1) {
            store.audit(a, "Responsável do processo alterado", "Processo", caseId);
        }
    }

    private String cnj(String value) {
        String text = optional(value, 30);
        if (text.isEmpty()) return "";
        if (!text.matches("[0-9.\\- ]+") || text.replaceAll("\\D", "").length() != 20) {
            throw bad("Informe os 20 dígitos do número CNJ ou deixe em branco.");
        }
        if (!Inbox.validCnj(text.replaceAll("\\D", ""))) {
            throw bad("Número CNJ inválido: confira os dígitos (o dígito verificador não confere).");
        }
        return text.replaceAll("\\D", "").replaceFirst("(\\d{7})(\\d{2})(\\d{4})(\\d)(\\d{2})(\\d{4})", "$1-$2.$3.$4.$5.$6");
    }

    @GetMapping("/cases/{id}")
    Map<String, Object> caseDetail(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        return Map.of("case", store.accessibleCase(a, id),
            "people", store.row("""
                select o.name as owner, b.name as backup, p.name as client from cases c join accounts o on o.id=c.owner_id
                join clients p on p.id=c.client_id left join accounts b on b.id=c.backup_id where c.id=?
                """, id),
            "lawyers", store.rows("select id,name from accounts where enabled and role in ('ADMIN','JURIDICO') order by name"),
            "updates", store.rows("select * from updates where case_id=? order by id desc", id),
            "tasks", store.rows("""
                select t.*, u.name as completed_by_name from tasks t left join accounts u on u.id=t.completed_by
                where t.case_id=? order by t.due_on,t.id
                """, id),
            "parties", store.rows("select * from case_parties where case_id=? order by kind, name", id),
            "movements", store.rows("select * from case_movements where case_id=? order by happened_at desc, id desc limit 300", id),
            "documents", store.rows("""
                select d.*, (select max(v.version) from document_versions v where v.document_id=d.id) as version
                from documents d where d.case_id=? order by d.id desc
                """, id));
    }

    record Update(String description, boolean shared) {}

    @PostMapping("/cases/{id}/updates")
    @Transactional
    void update(Principal principal, @PathVariable long id, @RequestBody Update input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        store.accessibleCase(a, id);
        long item = store.insert("insert into updates(case_id,description,shared) values(?,?,?)",
            id, required(input.description(), 4000), input.shared());
        store.audit(a, "Andamento registrado", "Andamento", item);
    }

    record Task(long caseId, String title, LocalDate dueOn, String kind, java.time.LocalTime dueTime, String location, Long revision) {}

    @PostMapping("/tasks")
    @Transactional
    void task(Principal principal, @RequestBody Task input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        store.accessibleCase(a, input.caseId());
        if (input.dueOn() == null) throw bad("Informe a data.");
        within(input.dueOn(), "Data do compromisso", 2, 5);
        long id = store.insert("insert into tasks(case_id,title,due_on,kind,due_time,location) values(?,?,?,?,?,?)",
            input.caseId(), required(input.title(), 180), input.dueOn(), choice(input.kind(), "Prazo", "Audiência", "Tarefa"),
            input.dueTime(), optional(input.location(), 200));
        store.audit(a, "Compromisso registrado", "Agenda", id);
    }

    @PutMapping("/tasks/{id}")
    @Transactional
    void editTask(Principal principal, @PathVariable long id, @RequestBody Task input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        var locked = store.row("select case_id,revision from tasks where id=? for update",id);
        store.accessibleCase(a, ((Number) locked.get("case_id")).longValue());
        checkRevision(input.revision(),locked);
        if (input.dueOn() == null) throw bad("Informe a data.");
        within(input.dueOn(), "Data do compromisso", 2, 5);
        store.write("update tasks set title=?,due_on=?,kind=?,due_time=?,location=? where id=?",
            required(input.title(), 180), input.dueOn(), choice(input.kind(), "Prazo", "Audiência", "Tarefa"),
            input.dueTime(), optional(input.location(), 200), id);
        store.audit(a, "Compromisso alterado", "Agenda", id);
    }

    @PutMapping("/tasks/{id}/complete")
    @Transactional
    void complete(Principal principal, @PathVariable long id, @RequestParam(required=false) Long revision) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        var locked = store.row("select case_id,revision from tasks where id=? for update",id);
        store.accessibleCase(a, ((Number)locked.get("case_id")).longValue());
        checkRevision(revision,locked);
        if (store.write("update tasks set completed_at=now(),completed_by=? where id=? and completed_at is null", a.id(), id) == 1) {
            store.audit(a, "Compromisso concluído", "Agenda", id);
        }
    }

    /** Desfaz a conclusão (prazo concluído por engano volta para a agenda, o painel e os avisos). */
    @PutMapping("/tasks/{id}/reopen")
    @Transactional
    void reopen(Principal principal, @PathVariable long id, @RequestParam(required=false) Long revision) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        var locked = store.row("select case_id,revision from tasks where id=? for update",id);
        store.accessibleCase(a, ((Number)locked.get("case_id")).longValue());
        checkRevision(revision,locked);
        if (store.write("update tasks set completed_at=null,completed_by=null where id=? and completed_at is not null", id) == 1) {
            store.audit(a, "Compromisso reaberto", "Agenda", id);
        }
    }

    record Receipt(BigDecimal amount, String method, LocalDate paidOn) {}
    record PaymentLink(String url) {}
    record Reversal(String reason) {}

    @PostMapping("/invoices/{id}/receipts")
    @Transactional
    void receipt(Principal principal, @PathVariable long id, @RequestBody Receipt input) {
        Account a = finance(principal);
        store.row("select id from invoices where id=? for update", id);
        Map<String, Object> balance = store.row("select amount,paid from invoice_balances where id=?", id);
        BigDecimal amount = money(input.amount());
        if (amount.compareTo(((BigDecimal) balance.get("amount")).subtract((BigDecimal) balance.get("paid"))) > 0) {
            throw bad("O recebimento excede o saldo desta parcela.");
        }
        if (input.paidOn() == null) throw bad("Informe a data do recebimento.");
        notFuture(input.paidOn(), "Data do recebimento");
        long receipt = store.insert("insert into receipts(invoice_id,amount,method,paid_on) values(?,?,?,?)",
            id, amount, choice(input.method(), "Pix", "Boleto", "Transferência", "Dinheiro", "Cartão"), input.paidOn());
        store.audit(a, "Recebimento registrado", "Recebimento", receipt);
    }

    @GetMapping("/invoices/{id}/receipts")
    List<Map<String, Object>> receipts(Principal principal, @PathVariable long id) {
        finance(principal);
        return store.rows("select * from receipts where invoice_id=? order by id desc", id);
    }

    @PutMapping("/receipts/{id}/reverse")
    @Transactional
    void reverse(Principal principal, @PathVariable long id, @RequestBody Reversal input) {
        Account a = finance(principal);
        long invoice = ((Number) store.row("select invoice_id from receipts where id=?", id).get("invoice_id")).longValue();
        store.row("select id from invoices where id=? for update", invoice);
        if (store.write("update receipts set reversed_at=now(),reversal_reason=? where id=? and reversed_at is null",
            required(input.reason(), 300), id) == 0) throw bad("Esse recebimento já foi estornado.");
        store.audit(a, "Recebimento estornado", "Recebimento", id);
    }

    @PutMapping("/invoices/{id}/link")
    @Transactional
    void link(Principal principal, @PathVariable long id, @RequestBody PaymentLink input) {
        Account a = finance(principal);
        store.row("select id from invoices where id=?", id);
        store.write("update invoices set payment_url=? where id=?", paymentUrl(input.url()), id);
        store.audit(a, "Link de cobrança atualizado", "Parcela", id);
    }

    record Expense(String description, String category, BigDecimal amount, LocalDate dueOn) {}

    @PostMapping("/expenses")
    @Transactional
    void expense(Principal principal, @RequestBody Expense input) {
        Account a = finance(principal);
        if (input.dueOn() == null) throw bad("Informe o vencimento.");
        within(input.dueOn(), "Vencimento", 2, 5);
        long id = store.insert("insert into expenses(description,category,amount,due_on) values(?,?,?,?)",
            required(input.description(), 180), choice(input.category(), "Operacional", "Custa processual", "Repasse"),
            money(input.amount()), input.dueOn());
        store.audit(a, "Despesa registrada", "Despesa", id);
    }

    record PaidOn(LocalDate paidOn) {}

    @PutMapping("/expenses/{id}/pay")
    @Transactional
    void pay(Principal principal, @PathVariable long id, @RequestBody PaidOn input) {
        Account a = finance(principal);
        if (input.paidOn() == null) throw bad("Informe a data do pagamento.");
        notFuture(input.paidOn(), "Data do pagamento");
        if (store.write("update expenses set paid_on=? where id=? and paid_on is null", input.paidOn(), id) == 1) {
            store.audit(a, "Despesa paga", "Despesa", id);
        }
    }

    private Account finance(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "FINANCEIRO");
        return a;
    }
}
