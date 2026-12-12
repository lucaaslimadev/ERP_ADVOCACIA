package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.ClassPathResource;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@Controller
class Access {
    private final Store store;
    private final PasswordEncoder passwords;
    private final String publicBase;
    private final SecureRandom random = new SecureRandom();

    Access(Store store, PasswordEncoder passwords,
           @Value("${PUBLIC_BASE_URL:http://localhost:4201}") String publicBase) {
        this.store = store;
        this.passwords = passwords;
        this.publicBase = publicBase.replaceFirst("/+$", "");
    }

    @GetMapping(value = {"/", "/index.html", "/portal/", "/editorial"}, produces = "text/html;charset=UTF-8")
    @ResponseBody
    String entry(HttpServletRequest request) throws IOException {
        return replaceContext("index.html", request);
    }

    @GetMapping(value = {"/manifest.webmanifest", "/portal/manifest.webmanifest"}, produces = "application/manifest+json")
    @ResponseBody
    String manifest(HttpServletRequest request) throws IOException {
        String resource = request.getServletPath().startsWith("/portal/")
            ? "portal/manifest.webmanifest" : "manifest.webmanifest";
        return replaceContext(resource, request);
    }

    private String replaceContext(String resource, HttpServletRequest request) throws IOException {
        try (var stream = new ClassPathResource("static/" + resource).getInputStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8)
                .replace("__ERP_CONTEXT__", request.getContextPath());
        }
    }

    @GetMapping("/api/session")
    @ResponseBody
    Map<String, Object> session(Principal principal, CsrfToken token) {
        if (principal == null) return Map.of("csrf", token.getToken());
        Account a = store.account(principal.getName());
        return Map.of("csrf", token.getToken(), "id", a.id(), "name", a.name(), "role", a.role());
    }

    @GetMapping("/api/health")
    @ResponseBody
    Map<String, String> health() {
        store.sql("select 1").query(Integer.class).single();
        return Map.of("status", "ok");
    }

    record TeamInput(String name, String email, String role, String password) {}

    @PostMapping("/api/team")
    @ResponseBody
    @Transactional
    void createTeam(Principal principal, @RequestBody TeamInput input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        long id = store.insert("insert into accounts(name,email,role,password_hash) values(?,?,?,?)",
            required(input.name(), 150), email(input.email()), choice(input.role(), "ADMIN", "JURIDICO", "FINANCEIRO", "EDITOR"),
            passwords.encode(password(input.password())));
        store.audit(a, "Usuário interno cadastrado", "Equipe", id);
    }

    record Enabled(boolean enabled, Long transferTo) {}

    @PutMapping("/api/team/{id}/enabled")
    @ResponseBody
    @Transactional
    void enabled(Principal principal, @PathVariable long id, @RequestBody Enabled input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        if (id == a.id()) throw bad("Sua própria conta não pode ser desativada nesta tela.");
        store.row("select id from accounts where id=? and role<>'CLIENTE' for update", id);
        if (!input.enabled()) {
            // Não deixa prazos sem dono: quem tem carteira só é suspenso transferindo-a (A-02).
            if (input.transferTo() != null) handover(a, id, input.transferTo());
            Map<String, Object> left = store.row("""
                select (select count(*) from cases where owner_id=? and status<>'Encerrado') as cases,
                       (select count(*) from tasks t join cases c on c.id=t.case_id where c.owner_id=? and t.completed_at is null) as tasks,
                       (select count(*) from oab_monitors where account_id=? and active) as monitors
                """, id, id, id);
            long cases = ((Number) left.get("cases")).longValue(), tasks = ((Number) left.get("tasks")).longValue(),
                monitors = ((Number) left.get("monitors")).longValue();
            if (cases + tasks + monitors > 0) {
                throw bad("Essa pessoa é responsável por " + cases + " processo(s) em andamento, " + tasks
                    + " compromisso(s) em aberto e " + monitors + " OAB monitorada(s). Escolha para quem transferir a carteira.");
            }
        }
        if (!input.enabled()) store.write("update cases set backup_id=null where backup_id=?", id);
        store.write("update accounts set enabled=?,session_version=session_version+1 where id=?", input.enabled(), id);
        store.audit(a, input.enabled() ? "Usuário reativado" : "Usuário desativado", "Equipe", id);
    }

    record Handover(Long toId) {}

    /** Transfere em lote processos, clientes, oportunidades e OABs monitoradas de uma pessoa para outra (A-02). */
    @PostMapping("/api/team/{id}/transferencia")
    @ResponseBody
    @Transactional
    Map<String, Integer> transfer(Principal principal, @PathVariable long id, @RequestBody Handover input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        store.row("select id from accounts where id=? and role<>'CLIENTE' for update", id);
        if (input.toId() == null) throw bad("Selecione para quem transferir.");
        return handover(a, id, input.toId());
    }

    private Map<String, Integer> handover(Account a, long from, long to) {
        if (from == to) throw bad("Escolha outra pessoa para receber a carteira.");
        store.row("select id from accounts where id=? and enabled and role in ('ADMIN','JURIDICO')", to);
        int cases = store.write("update cases set owner_id=?, backup_id=case when backup_id=? then null else backup_id end where owner_id=?", to, to, from);
        store.write("update cases set backup_id=case when owner_id=? then null else ? end where backup_id=?", to, to, from);
        int clients = store.write("update clients set owner_id=? where owner_id=?", to, from);
        int leads = store.write("update leads set owner_id=? where owner_id=?", to, from);
        int monitors = store.write("update oab_monitors set account_id=? where account_id=?", to, from);
        store.audit(a, "Carteira transferida: " + cases + " processo(s), " + clients + " cliente(s), " + leads
            + " oportunidade(s), " + monitors + " OAB(s) para o usuário #" + to, "Equipe", from);
        return Map.of("cases", cases, "clients", clients, "leads", leads, "monitors", monitors);
    }

    @PostMapping("/api/clients/{id}/invite")
    @ResponseBody
    @Transactional
    Map<String, String> invite(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        Map<String, Object> client = store.row("select email from clients where id=? for update", id);
        if (!store.rows("select id from accounts where client_id=? and enabled", id).isEmpty()) {
            throw bad("O portal já está ativo. Revogue o acesso antes de gerar um novo convite.");
        }
        String email = (String) client.get("email");
        if (email.isBlank()) throw bad("Cadastre o e-mail do cliente antes de gerar o convite.");
        store.write("update invites set used_at=now() where client_id=? and used_at is null", id);
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        long invite = store.insert("""
            insert into invites(client_id,email,token_hash,expires_at) values(?,?,?,now()+interval '48 hours')
            """, id, email, hash(token));
        store.audit(a, "Convite gerado", "Convite", invite);
        return Map.of("url", publicBase + "/portal/#convite=" + token);
    }

    @PutMapping("/api/clients/{id}/revoke")
    @ResponseBody
    @Transactional
    void revoke(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        store.row("select id from clients where id=? for update", id);
        store.write("update accounts set enabled=false,session_version=session_version+1 where client_id=?", id);
        store.write("update invites set used_at=now() where client_id=? and used_at is null", id);
        store.audit(a, "Acesso ao portal revogado", "Cliente", id);
    }

    record Activation(String token, String password) {}

    @PostMapping("/api/activate")
    @ResponseBody
    @Transactional
    Map<String, String> activate(@RequestBody Activation input) {
        String token = required(input.token(), 100);
        String digest = hash(token);
        Map<String, Object> initial = store.row("select client_id from invites where token_hash=?", digest);
        long client = ((Number) initial.get("client_id")).longValue();
        Map<String, Object> person = store.row("select name,email from clients where id=? for update", client);
        Map<String, Object> invite = store.row("""
            select id,email from invites where token_hash=? and used_at is null and expires_at>now()
            """, digest);
        if (!person.get("email").equals(invite.get("email"))) throw bad("Solicite um novo convite.");
        String encoded = passwords.encode(password(input.password()));
        store.write("""
            insert into accounts(name,email,role,password_hash,client_id) values(?,?,'CLIENTE',?,?)
            on conflict(client_id) do update set name=excluded.name,email=excluded.email,
                password_hash=excluded.password_hash,enabled=true,session_version=accounts.session_version+1
            """, person.get("name"), person.get("email"), encoded, client);
        store.write("update invites set used_at=now() where id=?", invite.get("id"));
        store.audit(null, "Convite ativado", "Cliente", client);
        return Map.of("email", (String) person.get("email"));
    }

    @GetMapping("/api/portal")
    @ResponseBody
    Map<String, List<Map<String, Object>>> portal(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("CLIENTE");
        return Map.of(
            "contracts", store.rows("""
                select id,description,total,signed_on,status from contracts where client_id=? and portal_visible and status='Ativo'
                order by id desc
                """,a.clientId()),
            "profile", store.rows("select name,email,phone from clients where id=?", a.clientId()),
            "office", store.rows("select name,phone from office_settings where id=1"),
            "requests", store.rows("""
                select id,subject,message,case when status in ('Respondida','Encerrada') then reply else '' end as reply,
                       status,created_at,updated_at from client_requests
                where client_id=? order by id desc
                """, a.clientId()),
            "cases", store.rows("select id,title,cnj,area,status from cases where client_id=? and shared order by id desc", a.clientId()),
            "updates", store.rows("""
                select u.id,u.case_id,u.description,u.created_at from updates u join cases c on c.id=u.case_id
                where c.client_id=? and c.shared and u.shared order by u.id desc
                """, a.clientId()),
            "documents", store.rows("""
                select d.id,d.case_id,d.name,d.created_at from documents d join cases c on c.id=d.case_id
                where c.client_id=? and c.shared and d.shared order by d.id desc
                """, a.clientId()),
            "invoices", store.rows("""
                select b.id,b.description,b.installment,b.amount,b.due_on,b.paid,
                       case when b.paid=0 then b.payment_url end as payment_url,
                       case when b.paid=0 then b.pix_payload end as pix_payload
                from invoice_balances b join contracts c on c.id=b.contract_id
                where b.client_id=? and c.portal_visible and c.status='Ativo' order by b.due_on,b.id
                """, a.clientId()),
            "receipts", store.rows("""
                select r.id,r.invoice_id,r.amount,r.method,r.paid_on
                from receipts r join invoice_balances b on b.id=r.invoice_id join contracts c on c.id=b.contract_id
                where b.client_id=? and c.portal_visible and c.status='Ativo' and r.reversed_at is null
                order by r.paid_on desc,r.id desc
                """, a.clientId()));
    }
}
