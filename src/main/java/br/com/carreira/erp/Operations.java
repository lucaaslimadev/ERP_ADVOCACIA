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

    Operations(Store store) {
        this.store = store;
    }

    @GetMapping("/work")
    Map<String, Object> work(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO", "FINANCEIRO");
        boolean legal = a.is("ADMIN", "JURIDICO");
        boolean finance = a.is("ADMIN", "FINANCEIRO");
        boolean admin = a.is("ADMIN");
        List<Map<String, Object>> cases = legal ? store.rows("""
            select c.*, p.name as client, a.name as owner from cases c
            join clients p on p.id=c.client_id join accounts a on a.id=c.owner_id
            where (? or c.owner_id=?) order by c.id desc
            """, admin, a.id()) : List.of();
        List<Map<String, Object>> tasks = legal ? store.rows("""
            select t.*, c.title as case_title from tasks t join cases c on c.id=t.case_id
            where (? or c.owner_id=?) order by t.completed_at nulls first, t.due_on, t.id
            """, admin, a.id()) : List.of();
        Map<String, Object> work = new java.util.LinkedHashMap<>(Map.of(
            "clients", store.rows("""
                select c.*, exists(select 1 from accounts a where a.client_id=c.id and a.enabled) as portal_active
                from clients c where (? or c.owner_id=? or exists(select 1 from cases g where g.client_id=c.id and g.owner_id=?))
                order by c.name
                """, a.is("ADMIN", "FINANCEIRO"), a.id(), a.id()),
            "cases", cases, "tasks", tasks,
            "invoices", finance ? store.rows("""
                select b.*, p.name as client from invoice_balances b join clients p on p.id=b.client_id
                order by b.due_on, b.id
                """) : List.of(),
            "expenses", finance ? store.rows("select * from expenses order by due_on, id") : List.of(),
             "leads", legal ? store.rows("""
                select l.*,u.name as owner,t.due_on as intake_due from leads l
                left join accounts u on u.id=l.owner_id
                left join intake_tasks t on t.lead_id=l.id and t.completed_at is null
                where (? or l.owner_id=?) order by l.created_at desc
                """, admin,a.id()) : List.of(),
            "support", legal ? store.rows("""
                select r.*,c.name as client,t.due_on as intake_due from client_requests r
                join clients c on c.id=r.client_id
                left join intake_tasks t on t.request_id=r.id and t.completed_at is null
                where (? or c.owner_id=? or exists(select 1 from cases ca where ca.client_id=c.id and ca.owner_id=?))
                order by r.created_at desc
                """, admin,a.id(),a.id()) : List.of(),
            "team", admin ? store.rows("""
                select id,name,email,role,enabled from accounts where role<>'CLIENTE' order by name
                """) : List.of(),
            "audit", admin ? store.rows("""
                select l.*, a.name as actor from audit l left join accounts a on a.id=l.account_id
                order by l.id desc limit 100
                """) : List.of()));
        work.put("contracts", finance ? store.rows("""
            select c.*, p.name as client from contracts c join clients p on p.id=c.client_id order by c.id desc
            """) : List.of());
        return work;
    }

    record Person(String name, String email, String phone) {}

    @PostMapping("/clients")
    @Transactional
    Map<String, Long> client(Principal principal, @RequestBody Person input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "FINANCEIRO");
        String address = email(input.email());
        store.lockClientEmail(address);
        if (!store.rows("select id from clients where lower(email)=? limit 1", address).isEmpty()) {
            throw bad("Já existe um cliente com este e-mail.");
        }
        long id = store.insert("insert into clients(name,email,phone) values (?,?,?)",
            required(input.name(), 160), address, optional(input.phone(), 40));
        store.audit(a, "Cliente cadastrado", "Cliente", id);
        return Map.of("id", id);
    }

    record CaseInput(long clientId, Long ownerId, String title, String cnj, String area, String notes, boolean shared, String status) {}

    @PostMapping("/cases")
    @Transactional
    Map<String, Long> createCase(Principal principal, @RequestBody CaseInput input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        long owner = a.is("ADMIN") && input.ownerId() != null ? input.ownerId() : a.id();
        if (!a.is("ADMIN")) {
            store.row("""
                select c.id from clients c where c.id=? and (c.owner_id=? or
                    exists(select 1 from cases ca where ca.client_id=c.id and ca.owner_id=?))
                """, input.clientId(), a.id(), a.id());
        }
        store.row("select id from accounts where id=? and enabled and role in ('ADMIN','JURIDICO')", owner);
        long id = store.insert("""
            insert into cases(client_id,owner_id,title,cnj,area,notes,shared) values(?,?,?,?,?,?,?)
            """, input.clientId(), owner, required(input.title(), 180), cnj(input.cnj()),
            required(input.area(), 60), optional(input.notes(), 6000), input.shared());
        store.audit(a, "Processo cadastrado", "Processo", id);
        return Map.of("id", id);
    }

    @PutMapping("/cases/{id}")
    @Transactional
    void editCase(Principal principal, @PathVariable long id, @RequestBody CaseInput input) {
        Account a = store.account(principal.getName());
        store.accessibleCase(a, id);
        a.require("ADMIN", "JURIDICO");
        store.write("update cases set title=?,cnj=?,area=?,notes=?,shared=?,status=? where id=?",
            required(input.title(), 180), cnj(input.cnj()), required(input.area(), 60),
            optional(input.notes(), 6000), input.shared(), choice(input.status(), "Em andamento", "Suspenso", "Encerrado"), id);
        store.audit(a, "Processo atualizado", "Processo", id);
    }

    private String cnj(String value) {
        String text = optional(value, 30);
        if (text.isEmpty()) return "";
        if (!text.matches("[0-9.\\- ]+") || text.replaceAll("\\D", "").length() != 20) {
            throw bad("Informe os 20 dígitos do número CNJ ou deixe em branco.");
        }
        return text.replaceAll("\\D", "").replaceFirst("(\\d{7})(\\d{2})(\\d{4})(\\d)(\\d{2})(\\d{4})", "$1-$2.$3.$4.$5.$6");
    }

    @GetMapping("/cases/{id}")
    Map<String, Object> caseDetail(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        return Map.of("case", store.accessibleCase(a, id),
            "updates", store.rows("select * from updates where case_id=? order by id desc", id),
            "tasks", store.rows("select * from tasks where case_id=? order by due_on,id", id),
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

    record Task(long caseId, String title, LocalDate dueOn, String kind) {}

    @PostMapping("/tasks")
    @Transactional
    void task(Principal principal, @RequestBody Task input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        store.accessibleCase(a, input.caseId());
        if (input.dueOn() == null) throw bad("Informe a data.");
        long id = store.insert("insert into tasks(case_id,title,due_on,kind) values(?,?,?,?)",
            input.caseId(), required(input.title(), 180), input.dueOn(), choice(input.kind(), "Prazo", "Audiência", "Tarefa"));
        store.audit(a, "Compromisso registrado", "Agenda", id);
    }

    @PutMapping("/tasks/{id}/complete")
    @Transactional
    void complete(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        long caseId = ((Number) store.row("select case_id from tasks where id=?", id).get("case_id")).longValue();
        store.accessibleCase(a, caseId);
        if (store.write("update tasks set completed_at=now() where id=? and completed_at is null", id) == 1) {
            store.audit(a, "Compromisso concluído", "Agenda", id);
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
