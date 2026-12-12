package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.Principal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Controle de horas: lançamentos manuais, cronômetro por pessoa e faturamento das horas de um cliente. */
@RestController
@RequestMapping("/api/horas")
class Timesheet {
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final Store store;

    Timesheet(Store store) {
        this.store = store;
    }

    @GetMapping
    Map<String, Object> list(Principal principal, @RequestParam(required = false) LocalDate de,
                             @RequestParam(required = false) LocalDate ate) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO", "FINANCEIRO");
        LocalDate end = ate == null ? Notices.today() : ate;
        LocalDate start = de == null ? end.withDayOfMonth(1) : de;
        boolean all = a.is("ADMIN", "FINANCEIRO");
        List<Map<String, Object>> entries = store.rows("""
            select t.*, u.name as lawyer, c.name as client, k.title as case_title,
                   case when t.minutes is null then null else round(t.minutes * coalesce(t.rate, u.hourly_rate, 0) / 60.0, 2) end as amount
            from time_entries t join accounts u on u.id=t.account_id join clients c on c.id=t.client_id
            left join cases k on k.id=t.case_id
            where t.minutes is not null and t.work_date between ? and ? and (? or t.account_id=?)
            order by t.work_date desc, t.id desc
            """, start, end, all, a.id());
        List<Map<String, Object>> unbilled = all ? store.rows("""
            select c.id as client_id, c.name as client, sum(t.minutes) as minutes,
                   sum(round(t.minutes * coalesce(t.rate, u.hourly_rate, 0) / 60.0, 2)) as amount,
                   bool_or(coalesce(t.rate, u.hourly_rate) is null) as missing_rate
            from time_entries t join clients c on c.id=t.client_id join accounts u on u.id=t.account_id
            where t.billable and t.invoice_id is null and t.minutes is not null
            group by c.id, c.name order by c.name
            """) : List.of();
        Map<String, Object> running = store.rows("""
            select t.*, c.name as client, k.title as case_title from time_entries t join clients c on c.id=t.client_id
            left join cases k on k.id=t.case_id where t.account_id=? and t.minutes is null
            """, a.id()).stream().findFirst().orElse(null);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("from", start);
        result.put("until", end);
        result.put("entries", entries);
        result.put("unbilled", unbilled);
        result.put("running", running);
        result.put("rate", store.row("select hourly_rate from accounts where id=?", a.id()).get("hourly_rate"));
        return result;
    }

    record Entry(Long clientId, Long caseId, LocalDate workDate, Integer minutes, String description, Boolean billable) {}

    @PostMapping
    @Transactional
    Map<String, Long> create(Principal principal, @RequestBody Entry input) {
        Account a = lawyer(principal);
        long client = client(a, input.clientId(), input.caseId());
        long id = store.insert("""
            insert into time_entries(account_id,client_id,case_id,work_date,minutes,description,billable,rate)
            values(?,?,?,?,?,?,?,(select hourly_rate from accounts where id=?))
            """, a.id(), client, input.caseId(), date(input.workDate()), minutes(input.minutes()),
            required(input.description(), 500), !Boolean.FALSE.equals(input.billable()), a.id());
        store.audit(a, "Horas lançadas", "Horas", id);
        return Map.of("id", id);
    }

    @PutMapping("/{id}")
    @Transactional
    void edit(Principal principal, @PathVariable long id, @RequestBody Entry input) {
        Account a = lawyer(principal);
        own(a, id);
        long client = client(a, input.clientId(), input.caseId());
        store.write("""
            update time_entries set client_id=?,case_id=?,work_date=?,minutes=?,description=?,billable=? where id=?
            """, client, input.caseId(), date(input.workDate()), minutes(input.minutes()),
            required(input.description(), 500), !Boolean.FALSE.equals(input.billable()), id);
        store.audit(a, "Lançamento de horas alterado", "Horas", id);
    }

    @DeleteMapping("/{id}")
    @Transactional
    void remove(Principal principal, @PathVariable long id) {
        Account a = lawyer(principal);
        own(a, id);
        store.write("delete from time_entries where id=?", id);
        store.audit(a, "Lançamento de horas removido", "Horas", id);
    }

    record Start(Long clientId, Long caseId, String description) {}

    @PostMapping("/cronometro")
    @Transactional
    Map<String, Long> start(Principal principal, @RequestBody Start input) {
        Account a = lawyer(principal);
        if (!store.rows("select id from time_entries where account_id=? and minutes is null", a.id()).isEmpty()) {
            throw bad("Já existe um cronômetro rodando. Pare o atual antes de iniciar outro.");
        }
        long client = client(a, input.clientId(), input.caseId());
        long id = store.insert("""
            insert into time_entries(account_id,client_id,case_id,work_date,started_at,description,rate)
            values(?,?,?,?,now(),?,(select hourly_rate from accounts where id=?))
            """, a.id(), client, input.caseId(), Notices.today(),
            optional(input.description(), 500).isEmpty() ? "Trabalho em andamento" : optional(input.description(), 500), a.id());
        return Map.of("id", id);
    }

    record Stop(String description, Boolean billable) {}

    @PutMapping("/cronometro/parar")
    @Transactional
    Map<String, Object> stop(Principal principal, @RequestBody(required = false) Stop input) {
        Account a = lawyer(principal);
        Map<String, Object> running = store.rows("""
            select id, greatest(1, ceil(extract(epoch from now()-started_at)/60))::int as minutes
            from time_entries where account_id=? and minutes is null for update
            """, a.id()).stream().findFirst().orElseThrow(() -> bad("Nenhum cronômetro rodando."));
        long id = ((Number) running.get("id")).longValue();
        int total = Math.min(1440, ((Number) running.get("minutes")).intValue());
        String description = input == null ? "" : optional(input.description(), 500);
        store.write("""
            update time_entries set minutes=?, description=case when ?='' then description else ? end,
                billable=coalesce(?, billable) where id=?
            """, total, description, description, input == null ? null : input.billable(), id);
        store.audit(a, "Cronômetro encerrado", "Horas", id);
        return Map.of("id", id, "minutes", total);
    }

    @DeleteMapping("/cronometro")
    @Transactional
    void discard(Principal principal) {
        Account a = lawyer(principal);
        store.write("delete from time_entries where account_id=? and minutes is null", a.id());
    }

    record Billing(long clientId, LocalDate until, LocalDate dueOn) {}

    /** Gera um contrato de horas já ativo e uma parcela com as horas faturáveis ainda não cobradas do cliente. */
    @PostMapping("/faturar")
    @Transactional
    Map<String, Object> bill(Principal principal, @RequestBody Billing input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "FINANCEIRO");
        if (input.dueOn() == null) throw bad("Informe o vencimento da cobrança.");
        LocalDate until = input.until() == null ? Notices.today() : input.until();
        store.row("select id from clients where id=? for update", input.clientId());
        List<Map<String, Object>> entries = store.rows("""
            select t.id, t.minutes, coalesce(t.rate, u.hourly_rate) as rate, u.name from time_entries t join accounts u on u.id=t.account_id
            where t.client_id=? and t.billable and t.invoice_id is null and t.minutes is not null and t.work_date <= ?
            """, input.clientId(), until);
        if (entries.isEmpty()) throw bad("Não há horas a faturar para este cliente até a data informada.");
        BigDecimal total = BigDecimal.ZERO;
        int minutes = 0;
        for (Map<String, Object> entry : entries) {
            if (entry.get("rate") == null) throw bad("Defina o valor da hora de " + entry.get("name") + " em Equipe e acessos.");
            int m = ((Number) entry.get("minutes")).intValue();
            minutes += m;
            total = total.add(((BigDecimal) entry.get("rate")).multiply(BigDecimal.valueOf(m))
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
        }
        if (total.signum() <= 0) throw bad("O valor das horas está zerado. Confira o valor da hora da equipe.");
        String description = "Horas trabalhadas até " + BR.format(until) + " (" + hours(minutes) + ")";
        long contract = store.insert("""
            insert into contracts(client_id,description,total,first_due,installment_count,status,activated_by,activated_at)
            values(?,?,?,?,1,'Ativo',?,now())
            """, input.clientId(), description, total, input.dueOn(), a.id());
        long invoice = store.insert("insert into invoices(contract_id,installment,amount,due_on) values(?,1,?,?)",
            contract, total, input.dueOn());
        store.write("update time_entries set invoice_id=? where id = any(?)", invoice,
            entries.stream().map(e -> ((Number) e.get("id")).longValue()).toArray(Long[]::new));
        store.audit(a, "Horas faturadas", "Contrato", contract);
        return Map.of("contractId", contract, "invoiceId", invoice, "total", total);
    }

    record Rate(BigDecimal rate) {}

    @PutMapping("/valor-hora/{accountId}")
    @Transactional
    void rate(Principal principal, @PathVariable long accountId, @RequestBody Rate input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        BigDecimal rate = input.rate() == null || input.rate().signum() == 0 ? null : money(input.rate());
        store.row("select id from accounts where id=? and role<>'CLIENTE'", accountId);
        store.write("update accounts set hourly_rate=? where id=?", rate, accountId);
        // Lançamentos ainda não cobrados passam a usar o novo valor.
        store.write("update time_entries set rate=? where account_id=? and invoice_id is null", rate, accountId);
        store.audit(a, "Valor da hora alterado", "Conta", accountId);
    }

    static String hours(int minutes) {
        return minutes / 60 + "h" + (minutes % 60 == 0 ? "" : String.format("%02d", minutes % 60));
    }

    private Account lawyer(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        return a;
    }

    private void own(Account a, long id) {
        Map<String, Object> entry = store.row("select account_id, invoice_id from time_entries where id=? for update", id);
        if (!a.is("ADMIN") && ((Number) entry.get("account_id")).longValue() != a.id()) throw bad("Só é possível alterar os próprios lançamentos.");
        if (entry.get("invoice_id") != null) throw bad("Este lançamento já foi faturado.");
    }

    private long client(Account a, Long clientId, Long caseId) {
        if (caseId != null) {
            Map<String, Object> c = store.accessibleCase(a, caseId);
            long owner = ((Number) c.get("client_id")).longValue();
            if (clientId != null && clientId != owner) throw bad("O processo não pertence ao cliente selecionado.");
            return owner;
        }
        if (clientId == null) throw bad("Selecione o cliente ou o processo.");
        if (!a.is("ADMIN")) {
            store.row("""
                select c.id from clients c where c.id=? and (c.owner_id=? or
                    exists(select 1 from cases ca where ca.client_id=c.id and ?=any(array[ca.owner_id,ca.backup_id])))
                """, clientId, a.id(), a.id());
        }
        return clientId;
    }

    private static LocalDate date(LocalDate value) {
        if (value == null) throw bad("Informe a data do trabalho.");
        if (value.isAfter(Notices.today())) throw bad("A data do trabalho não pode ser futura.");
        return value;
    }

    private static int minutes(Integer value) {
        if (value == null || value < 1 || value > 1440) throw bad("Informe a duração entre 1 minuto e 24 horas.");
        return value;
    }
}
