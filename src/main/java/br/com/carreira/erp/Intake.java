package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.security.Principal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Intake {
    private static final String[] STAGES = {"Novo", "Em triagem", "Atendido", "Consulta agendada",
        "Documentação solicitada", "Em análise", "Proposta enviada", "Em negociação", "Contrato fechado", "Encerrado"};
    private final Store store;
    private final EventQueue events;

    Intake(Store store, EventQueue events) {
        this.store = store;
        this.events = events;
    }

    private Account legal(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        return a;
    }

    private Map<String, Object> lead(Account a, long id, boolean lock) {
        return store.row("select * from leads where id=? and (? or owner_id=?)" + (lock ? " for update" : ""),
            id, a.is("ADMIN"), a.id());
    }

    record Opportunity(String name, String email, String phone, String source, String area, String message) {}

    @PostMapping("/leads")
    @Transactional
    Map<String, Long> create(Principal principal, @RequestBody Opportunity input) {
        Account a = legal(principal);
        long id = store.insert("""
            insert into leads(name,email,phone,source,area,message,owner_id) values(?,?,?,?,?,?,?)
            """, required(input.name(), 160), email(input.email()), optional(input.phone(), 40),
            required(input.source(), 80), optional(input.area(), 80), optional(input.message(), 5000), a.id());
        store.audit(a, "Oportunidade cadastrada", "Interessado", id);
        events.publish("CONTATO_RECEBIDO", id);
        return Map.of("id", id);
    }

    @GetMapping("/leads/{id}")
    Map<String, Object> details(Principal principal, @PathVariable long id) {
        Account a = legal(principal);
        Map<String, Object> lead = lead(a, id, false);
        return Map.of("lead", lead, "interactions", store.rows("""
            select i.*, u.name as owner from interactions i join accounts u on u.id=i.owner_id
            where i.lead_id=? order by i.happened_at desc,i.id desc
            """, id), "matches", a.is("ADMIN") ? store.rows("""
            select id,name,email from clients where lower(email)=lower(?) limit 10
            """, lead.get("email")) : List.of());
    }

    record Triage(String status, String notes, Long ownerId, LocalDate nextContactOn) {}

    @PutMapping("/leads/{id}")
    @Transactional
    void triage(Principal principal, @PathVariable long id, @RequestBody Triage input) {
        Account a = legal(principal);
        Map<String, Object> previous = lead(a, id, true);
        String status = choice(input.status(), STAGES);
        if (previous.get("converted_at") != null && !status.equals("Contrato fechado")) {
            throw bad("A oportunidade já está vinculada a um cliente.");
        }
        if (previous.get("converted_at") == null && status.equals("Contrato fechado")) {
            throw bad("Use Converter em cliente para concluir a contratação.");
        }
        Long owner = input.ownerId();
        if (owner != null) {
            a.require("ADMIN");
            store.row("select id from accounts where id=? and enabled and role in ('ADMIN','JURIDICO')", owner);
        }
        store.write("""
            update leads set status=?,notes=?,owner_id=coalesce(?,owner_id),next_contact_on=? where id=?
            """, status, optional(input.notes(), 3000), owner, input.nextContactOn(), id);
        store.audit(a, "Triagem atualizada", "Interessado", id);
    }

    record Conversion(Long existingClientId) {}

    @PostMapping("/leads/{id}/convert")
    @Transactional
    Map<String, Long> convert(Principal principal, @PathVariable long id, @RequestBody Conversion input) {
        Account a = legal(principal);
        Map<String, Object> current = lead(a, id, true);
        if (current.get("client_id") instanceof Number client) return Map.of("id", client.longValue());
        String email = (String) current.get("email");
        store.lockClientEmail(email);
        List<Long> matches = store.sql("select id from clients where lower(email)=? order by id", email).query(Long.class).list();
        Long selected = input.existingClientId();
        long clientId;
        if (selected != null) {
            a.require("ADMIN");
            if (!matches.contains(selected)) throw bad("Selecione um cliente cujo e-mail coincida com o da oportunidade.");
            clientId = selected;
        } else {
            if (!matches.isEmpty()) throw bad("Já existe um cadastro com este e-mail. A administração deve conferir e vincular o cliente.");
            clientId = store.insert("""
                insert into clients(name,email,phone,source,owner_id) values(?,?,?,?,?)
                """, current.get("name"), email, current.get("phone"), current.get("source"),
                current.get("owner_id") == null ? a.id() : current.get("owner_id"));
            store.audit(a, "Cliente cadastrado pela conversão", "Cliente", clientId);
        }
        store.write("update leads set client_id=?,converted_at=now(),status='Contrato fechado' where id=?", clientId, id);
        store.write("update interactions set client_id=? where lead_id=?", clientId, id);
        store.write("update intake_tasks set completed_at=coalesce(completed_at,now()) where lead_id=?", id);
        store.audit(a, "Oportunidade convertida", "Interessado", id);
        store.audit(a, "Oportunidade vinculada", "Cliente", clientId);
        return Map.of("id", clientId);
    }

    record Interaction(String channel, OffsetDateTime happenedAt, Integer durationMinutes,
                       String subject, String description, String nextSteps) {}

    @PostMapping("/leads/{id}/interactions")
    @Transactional
    void leadInteraction(Principal principal, @PathVariable long id, @RequestBody Interaction input) {
        Account a = legal(principal);
        Object client = lead(a, id, true).get("client_id");
        record(a, id, client instanceof Number number ? number.longValue() : null, input);
    }

    @PostMapping("/clients/{id}/interactions")
    @Transactional
    void clientInteraction(Principal principal, @PathVariable long id, @RequestBody Interaction input) {
        Account a = legal(principal);
        requireClient(a, id);
        record(a, null, id, input);
    }

    private void record(Account a, Long leadId, Long clientId, Interaction input) {
        if (input.happenedAt() == null) throw bad("Informe data e horário do atendimento.");
        int minutes = input.durationMinutes() == null ? 0 : input.durationMinutes();
        if (minutes < 0 || minutes > 1440) throw bad("Informe uma duração de 0 a 1440 minutos.");
        long id = store.insert("""
            insert into interactions(lead_id,client_id,owner_id,channel,happened_at,duration_minutes,subject,description,next_steps)
            values(?,?,?,?,?,?,?,?,?)
            """, leadId, clientId, a.id(), choice(input.channel(), "Presencial","Telefone","WhatsApp","E-mail",
                "Videoconferência","Consulta","Administrativo","Outro"), input.happenedAt(), minutes,
            required(input.subject(), 160), required(input.description(), 6000), optional(input.nextSteps(), 3000));
        store.audit(a, "Atendimento registrado", "Atendimento", id);
    }

    private Map<String, Object> requireClient(Account a, long id) {
        return store.row("""
            select * from clients c where c.id=? and (? or c.owner_id=?
                or exists(select 1 from cases ca where ca.client_id=c.id and ?=any(array[ca.owner_id,ca.backup_id])))
            """, id, a.is("ADMIN","FINANCEIRO"), a.id(), a.id());
    }

    @GetMapping("/clients/{id}")
    Map<String, Object> client(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN","JURIDICO","FINANCEIRO");
        var client = requireClient(a, id);
        boolean legal = a.is("ADMIN","JURIDICO");
        return Map.of("client", client, "cases", legal ? store.rows("""
            select id,title,cnj,area,status from cases where client_id=? and (? or ?=any(array[owner_id,backup_id])) order by id desc
            """, id, a.is("ADMIN"), a.id()) : List.of(),
            "interactions", legal ? store.rows("""
                select i.*,u.name as owner from interactions i join accounts u on u.id=i.owner_id
                where i.client_id=? and (? or i.owner_id=?) order by i.happened_at desc,i.id desc
                """, id, a.is("ADMIN"), a.id()) : List.of(),
            "invoices", a.is("ADMIN","FINANCEIRO") ? store.rows("""
                select id,description,installment,amount,paid,due_on from invoice_balances
                where client_id=? order by due_on,id
                """, id) : List.of());
    }

    record RequestInput(String subject, String message) {}

    @PostMapping("/portal/requests")
    @Transactional
    void request(Principal principal, @RequestBody RequestInput input) {
        Account a = store.account(principal.getName());
        a.require("CLIENTE");
        long id = store.insert("insert into client_requests(client_id,subject,message) values(?,?,?)",
            a.clientId(), required(input.subject(), 160), required(input.message(), 3000));
        store.audit(a, "Solicitação criada pelo portal", "Solicitação", id);
        events.publish("SOLICITACAO_RECEBIDA", id);
    }

    record Reply(String reply, String status) {}

    @PutMapping("/support/{id}")
    @Transactional
    void reply(Principal principal, @PathVariable long id, @RequestBody Reply input) {
        Account a = legal(principal);
        Number client = (Number) store.row("select client_id from client_requests where id=? for update", id).get("client_id");
        requireClient(a, client.longValue());
        String status = choice(input.status(), "Recebida","Em atendimento","Respondida","Encerrada");
        String reply = "Respondida".equals(status) ? required(input.reply(), 3000) : optional(input.reply(), 3000);
        store.write("update client_requests set reply=?,status=?,updated_at=now() where id=?", reply, status, id);
        if (List.of("Respondida","Encerrada").contains(status)) {
            store.write("update intake_tasks set completed_at=coalesce(completed_at,now()) where request_id=?", id);
        } else {
            store.write("update intake_tasks set completed_at=null where request_id=?", id);
        }
        store.audit(a, "Solicitação atualizada", "Solicitação", id);
    }
}
