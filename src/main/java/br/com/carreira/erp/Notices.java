package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.HtmlUtils;

/**
 * Robô de intimações: busca no DJEN (API pública do CNJ) as comunicações das OABs monitoradas, vincula ao
 * processo pelo número CNJ, registra o andamento e cria a tarefa de análise na agenda.
 * A busca roda no servidor (agendada) e também no navegador da equipe: o DJEN só atende IPs do Brasil,
 * e o navegador do escritório cobre servidores hospedados fora do país. Os dois caminhos usam importItems.
 */
@RestController
@RequestMapping("/api")
class Notices {
    private static final Logger LOG = Logger.getLogger(Notices.class.getName());
    static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Primeira busca de uma OAB nova: o mesmo limite das buscas seguintes (30 dias), para não perder prazos em curso. */
    static final int FIRST_WINDOW_DAYS = 30;
    private static final int MAX_WINDOW_DAYS = 30;

    private final Store store;
    private final Deadlines deadlines;
    private final Mail mail;
    private final Inbox inbox;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private final String apiUrl;
    private final boolean scheduled;

    Notices(Store store, Deadlines deadlines, Mail mail, Inbox inbox, ObjectMapper json, PlatformTransactionManager manager,
            @Value("${DJEN_API_URL:https://comunicaapi.pje.jus.br/api/v1/comunicacao}") String apiUrl,
            @Value("${DJEN_AGENDADO:true}") boolean scheduled) {
        this.store = store;
        this.deadlines = deadlines;
        this.mail = mail;
        this.inbox = inbox;
        this.json = json;
        this.transaction = new TransactionTemplate(manager);
        this.apiUrl = apiUrl;
        this.scheduled = scheduled;
    }

    static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    // ---------- consulta ----------

    static final int NOTICE_PAGE = 100;

    @GetMapping("/intimacoes")
    Map<String, Object> list(Principal principal, @RequestParam(name = "pagina", defaultValue = "1") int page) {
        Account a = legal(principal);
        boolean admin = a.is("ADMIN");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("monitors", store.rows("""
            select m.*, a.name as lawyer,
                coalesce(m.synced_until - 3, ?::date - ?) as sync_from, ?::date as sync_until
            from oab_monitors m join accounts a on a.id=m.account_id
            where (? or m.account_id=?) order by a.name, m.oab_uf, m.oab_number
            """, today(), FIRST_WINDOW_DAYS, today(), admin, a.id()));
        // Pendentes: todas, em páginas, da mais antiga (prazo mais próximo) para a mais nova, com o total real.
        String visible = "(? or m.account_id=? or ?=any(array[c.owner_id,c.backup_id]))";
        long pendingTotal = store.sql("""
            select count(*) from court_notices n left join oab_monitors m on m.id=n.monitor_id left join cases c on c.id=n.case_id
            where n.status='Pendente' and """ + visible, admin, a.id(), a.id()).query(Long.class).single();
        int pages = (int) Math.max(1, (pendingTotal + NOTICE_PAGE - 1) / NOTICE_PAGE);
        int current = Math.min(Math.max(page, 1), pages);
        String columns = """
            select n.*, c.title as case_title, c.owner_id as case_owner_id, o.name as case_owner, m.oab_number, m.oab_uf,
                   d.due_on as deadline_on, i.name as imported_by_name
            from court_notices n
            left join oab_monitors m on m.id=n.monitor_id
            left join cases c on c.id=n.case_id
            left join tasks d on d.id=n.deadline_task_id
            left join accounts i on i.id=n.imported_by
            left join accounts o on o.id=c.owner_id
            where """ + visible;
        List<Map<String, Object>> notices = new java.util.ArrayList<>(store.rows(columns + """
             and n.status='Pendente' order by n.term_starts_on, n.made_available_on, n.id limit ? offset ?
            """, admin, a.id(), a.id(), NOTICE_PAGE, (current - 1) * NOTICE_PAGE));
        notices.addAll(store.rows(columns + """
             and n.status<>'Pendente' and n.created_at > now() - interval '60 days' order by n.handled_at desc nulls last, n.id desc limit 200
            """, admin, a.id(), a.id()));
        result.put("notices", notices);
        result.put("pending_total", pendingTotal);
        result.put("page", current);
        result.put("pages", pages);
        result.put("page_size", NOTICE_PAGE);
        result.put("holidays", store.rows("""
            select * from holidays where day >= ?::date - 31 order by day
            """, today()));
        result.put("emails", store.rows("""
            select e.id,e.cnj,e.case_id,e.sender,e.subject,e.snippet,e.received_at,e.task_id,c.title as case_title
            from inbound_emails e left join cases c on c.id=e.case_id
            where e.created_at > now() - interval '60 days' and (? or ?=any(array[c.owner_id,c.backup_id]))
            order by e.received_at desc limit 200
            """, admin, a.id()));
        Map<String, Object> mailbox = new LinkedHashMap<>(store.row("select last_check_at,last_error from mailbox_state where id=1"));
        mailbox.put("receiving", inbox.configured());
        mailbox.put("sending", mail.configured());
        result.put("mailbox", mailbox);
        result.put("lawyers", admin ? store.rows("""
            select id,name from accounts where enabled and role in ('ADMIN','JURIDICO') order by name
            """) : List.of());
        return result;
    }

    // ---------- OABs monitoradas ----------

    record MonitorInput(Long accountId, String oabNumber, String oabUf) {}

    @PostMapping("/intimacoes/monitores")
    @Transactional
    Map<String, Long> monitor(Principal principal, @RequestBody MonitorInput input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        if (input.accountId() == null) throw bad("Selecione o advogado.");
        store.row("select id from accounts where id=? and enabled and role in ('ADMIN','JURIDICO')", input.accountId());
        String number = required(input.oabNumber(), 12).replaceAll("\\D", "").replaceFirst("^0+", "");
        String uf = required(input.oabUf(), 2).toUpperCase(java.util.Locale.ROOT);
        if (!number.matches("[0-9]{1,7}")) throw bad("Informe o número da OAB, só com dígitos.");
        if (!uf.matches("[A-Z]{2}")) throw bad("Informe a UF da OAB.");
        if (!store.rows("select id from oab_monitors where oab_number=? and oab_uf=?", number, uf).isEmpty()) {
            throw bad("Essa OAB já está sendo monitorada.");
        }
        long id = store.insert("insert into oab_monitors(account_id,oab_number,oab_uf) values(?,?,?)",
            input.accountId(), number, uf);
        store.audit(a, "OAB monitorada no DJEN", "Monitoramento", id);
        return Map.of("id", id);
    }

    record Active(boolean active) {}

    @PutMapping("/intimacoes/monitores/{id}/ativo")
    @Transactional
    void toggle(Principal principal, @PathVariable long id, @RequestBody Active input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        store.row("select id from oab_monitors where id=?", id);
        store.write("update oab_monitors set active=? where id=?", input.active(), id);
        store.audit(a, input.active() ? "Monitoramento reativado" : "Monitoramento pausado", "Monitoramento", id);
    }

    // ---------- importação (navegador) ----------

    record Import(List<JsonNode> items, LocalDate until) {}

    @PostMapping("/intimacoes/monitores/{id}/importacao")
    @Transactional
    Map<String, Integer> importFromBrowser(Principal principal, @PathVariable long id, @RequestBody Import input) {
        Account a = legal(principal);
        monitorFor(a, id);
        if (input.items() == null || input.items().size() > 3000) throw bad("Lote de intimações inválido.");
        if (input.until() == null || input.until().isAfter(today())) throw bad("Período de busca inválido.");
        int[] result = importItems(id, input.items(), "Navegador", a);
        store.write("update oab_monitors set synced_until=greatest(coalesce(synced_until,?),?),last_sync_at=now(),last_error=null where id=?",
            input.until(), input.until(), id);
        return Map.of("received", input.items().size(), "imported", result[0], "linked", result[1]);
    }

    record Failure(String error) {}

    @PutMapping("/intimacoes/monitores/{id}/falha")
    @Transactional
    void browserFailure(Principal principal, @PathVariable long id, @RequestBody Failure input) {
        Account a = legal(principal);
        monitorFor(a, id);
        store.write("update oab_monitors set last_error=? where id=?", optional(input.error(), 300), id);
    }

    // ---------- importação (servidor, agendada) ----------

    @Scheduled(cron = "${DJEN_CRON:0 0 7,12,18 * * *}", zone = "America/Sao_Paulo")
    void scheduledSync() {
        if (!scheduled) return;
        List<Map<String, Object>> monitors = store.rows("""
            select id, oab_number, oab_uf, coalesce(synced_until - 3, ?::date - ?) as sync_from
            from oab_monitors where active order by id
            """, today(), FIRST_WINDOW_DAYS);
        for (Map<String, Object> m : monitors) {
            long id = ((Number) m.get("id")).longValue();
            LocalDate until = today();
            try {
                List<JsonNode> items = fetch((String) m.get("oab_number"), (String) m.get("oab_uf"),
                    ((java.sql.Date) m.get("sync_from")).toLocalDate(), until);
                transaction.executeWithoutResult(status -> {
                    importItems(id, items, "Servidor", null);
                    store.write("update oab_monitors set synced_until=?,last_sync_at=now(),last_error=null where id=?", until, id);
                });
            } catch (Exception error) {
                LOG.log(Level.WARNING, "Falha ao consultar o DJEN para o monitoramento " + id, error);
                String message = error instanceof IllegalStateException ? error.getMessage() : "Falha ao consultar o DJEN no servidor.";
                store.write("update oab_monitors set last_error=? where id=?", message, id);
            }
            pause(1500);
        }
    }

    List<JsonNode> fetch(String oab, String uf, LocalDate from, LocalDate until) throws IOException, InterruptedException {
        if (from.plusDays(MAX_WINDOW_DAYS).isBefore(until)) {
            List<JsonNode> combined = new ArrayList<>();
            for (LocalDate start = from; !start.isAfter(until); start = start.plusDays(MAX_WINDOW_DAYS + 1)) {
                LocalDate end = start.plusDays(MAX_WINDOW_DAYS);
                combined.addAll(fetch(oab,uf,start,end.isAfter(until) ? until : end));
            }
            return combined;
        }
        List<JsonNode> items = new ArrayList<>();
        var seen = new java.util.HashSet<Long>();
        int expected = -1;
        for (int page = 1; page <= 30; page++) {
            String query = "numeroOab=" + enc(oab) + "&ufOab=" + enc(uf) + "&dataDisponibilizacaoInicio=" + from
                + "&dataDisponibilizacaoFim=" + until + "&itensPorPagina=100&pagina=" + page;
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl + "?" + query))
                .timeout(Duration.ofSeconds(40)).header("Accept", "application/json").GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 403) {
                throw new IllegalStateException("O DJEN recusou o servidor (HTTP 403): ele só atende acessos do Brasil. A busca pelo navegador continua funcionando.");
            }
            if (response.statusCode() == 429) throw new IllegalStateException("Limite de consultas do DJEN atingido. Nova tentativa no próximo horário.");
            if (response.statusCode() != 200) throw new IllegalStateException("O DJEN respondeu HTTP " + response.statusCode() + ".");
            JsonNode body = json.readTree(response.body());
            int count = pageCount(body, expected);
            if (count > 3000) {
                if (!from.isBefore(until)) throw incomplete();
                LocalDate mid = from.plusDays(java.time.temporal.ChronoUnit.DAYS.between(from, until) / 2);
                items.addAll(fetch(oab, uf, from, mid));
                items.addAll(fetch(oab, uf, mid.plusDays(1), until));
                return items;
            }
            expected = count;
            for (JsonNode item : body.path("items")) {
                long id = item.path("id").asLong(0);
                if (id <= 0 || !seen.add(id)) throw incomplete();
                items.add(item);
            }
            if (items.size() == expected) return items;
            if (items.size() > expected || body.path("items").isEmpty()) throw incomplete();
            pause(1500);
        }
        throw incomplete();
    }

    static int pageCount(JsonNode body, int expected) {
        if (body == null || !body.path("items").isArray() || !body.path("count").asText().matches("[0-9]{1,9}"))
            throw incomplete();
        int count = Integer.parseInt(body.path("count").asText());
        if (expected >= 0 && count != expected) throw incomplete();
        return count;
    }

    private static IllegalStateException incomplete() {
        return new IllegalStateException("Busca incompleta no DJEN. Confira as publicações e repita a busca.");
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Grava as comunicações sem duplicar. Retorna {novas, vinculadas a processo}.
     *
     * <p>O lote do navegador vem do computador de quem usa o ERP e não é confiável (auditoria B1). Por isso, nele:
     * só entram itens que citam a OAB do monitor; um envio nunca altera intimação gravada por outro monitor (nem
     * a cancela); o vínculo automático só acontece com processo de quem importa (ou do dono do monitor, ou pelo
     * ADMIN); e um id do DJEN que chega com conteúdo diferente do já gravado fica marcado para conferência.
     * A conferência definitiva contra o DJEN depende da busca pelo servidor (plano 4.6).
     */
    int[] importItems(long monitorId, List<JsonNode> items, String source, Account actor) {
        Deadlines.Calendar calendar = deadlines.calendar();
        boolean browser = "Navegador".equals(source);
        Map<String, Object> monitor = store.row("select account_id,oab_number,oab_uf from oab_monitors where id=?", monitorId);
        long monitorOwner = ((Number) monitor.get("account_id")).longValue();
        int imported = 0, linked = 0;
        for (JsonNode item : items) {
            long djenId = item.path("id").asLong(0);
            String digits = item.path("numero_processo").asText("").replaceAll("\\D", "");
            if (djenId <= 0 || digits.length() != 20) continue;
            if (browser && !citesOab(item, (String) monitor.get("oab_number"), (String) monitor.get("oab_uf"))) continue;
            LocalDate available;
            try {
                available = LocalDate.parse(item.path("data_disponibilizacao").asText(""));
            } catch (DateTimeParseException e) {
                continue;
            }
            if (available.isAfter(today().plusDays(1)) || available.isBefore(today().minusYears(2))) continue;
            Deadlines.Term term = calendar.term(available);
            boolean cancelled = !item.path("ativo").asBoolean(true) || hasValue(item.path("data_cancelamento"));
            String cnj = digits.replaceFirst("(\\d{7})(\\d{2})(\\d{4})(\\d)(\\d{2})(\\d{4})", "$1-$2.$3.$4.$5.$6");
            String parties = names(item.path("destinatarios"), p -> text(p, "nome", 120)
                + (p.path("polo").asText("").isBlank() ? "" : " (" + polo(p.path("polo").asText()) + ")"));
            String lawyers = names(item.path("destinatarioadvogados"), p -> {
                JsonNode adv = p.path("advogado");
                return text(adv, "nome", 120) + " · OAB " + text(adv, "numero_oab", 12) + "/" + text(adv, "uf_oab", 2);
            });
            String type = text(item, "tipoComunicacao", 80);
            var existing = store.rows("select id,monitor_id,cnj,made_available_on,notice_type,cancelled from court_notices where djen_id=? for update", djenId);
            if (!existing.isEmpty()) {
                Map<String, Object> old = existing.getFirst();
                long id = ((Number) old.get("id")).longValue();
                boolean sameMonitor = old.get("monitor_id") != null && ((Number) old.get("monitor_id")).longValue() == monitorId;
                boolean differs = !cnj.equals(old.get("cnj")) || !available.equals(((java.sql.Date) old.get("made_available_on")).toLocalDate())
                    || !type.equals(old.get("notice_type"));
                if (differs) {
                    // Duas versões do mesmo id: não sobrescreve nenhuma, marca para a equipe conferir no DJEN.
                    store.write("""
                        update court_notices set disputed_at=coalesce(disputed_at,now()), dispute_note=? where id=?
                        """, limit("Outro envio (" + source.toLowerCase(java.util.Locale.ROOT) + ") trouxe processo " + cnj
                            + ", disponibilizada em " + BR.format(available) + (type.isBlank() ? "" : ", " + type)
                            + ". Confira no DJEN qual é a versão correta.", 500), id);
                    store.audit(actor, "Intimação com versões divergentes", "Intimação", id);
                } else if (cancelled && !Boolean.TRUE.equals(old.get("cancelled")) && (!browser || sameMonitor)) {
                    store.write("update court_notices set cancelled=true where id=?", id);
                    cancelReview(id, actor, text(item, "motivo_cancelamento", 300));
                }
                continue;
            }
            long id = store.insert("""
                insert into court_notices(djen_id,monitor_id,cnj,court,organ,notice_type,class_name,body,link,parties,lawyers,
                    made_available_on,published_on,term_starts_on,cancelled,source,imported_by)
                values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, djenId, monitorId, cnj, text(item, "siglaTribunal", 20), text(item, "nomeOrgao", 300),
                    type, text(item, "nomeClasse", 200), plain(item.path("texto").asText("")),
                    link(item.path("link").asText("")), parties, lawyers, available, term.publishedOn(), term.startsOn(),
                    cancelled, source, actor == null ? null : actor.id());
            imported++;
            var match = store.rows("select id,owner_id from cases where cnj=?", cnj);
            if (!match.isEmpty()) {
                long owner = ((Number) match.getFirst().get("owner_id")).longValue();
                boolean trusted = !browser || actor.is("ADMIN") || owner == actor.id() || owner == monitorOwner;
                // Vinda do navegador para processo de outro advogado: fica pendente "sem processo" até o servidor,
                // o ADMIN ou o responsável conferirem (evita andamento e tarefa forjados em processo alheio).
                if (trusted) {
                    attach(id, ((Number) match.getFirst().get("id")).longValue(), actor);
                    if (cancelled) cancelReview(id, actor, text(item, "motivo_cancelamento", 300));
                    linked++;
                }
            }
        }
        return new int[]{imported, linked};
    }

    /** O item cita a OAB do monitor entre os advogados destinatários? */
    static boolean citesOab(JsonNode item, String number, String uf) {
        for (JsonNode p : item.path("destinatarioadvogados")) {
            JsonNode adv = p.path("advogado");
            String n = adv.path("numero_oab").asText("").replaceAll("\\D", "").replaceFirst("^0+", "");
            if (n.equals(number) && adv.path("uf_oab").asText("").equalsIgnoreCase(uf)) return true;
        }
        return false;
    }

    /**
     * Intimação cancelada no DJEN: a tarefa "Analisar intimação" é concluída com o motivo no andamento do processo,
     * para não ficar um prazo fantasma na agenda (auditoria A-08). A intimação continua visível como cancelada.
     */
    private void cancelReview(long noticeId, Account actor, String reason) {
        Map<String, Object> n = store.row("select case_id, review_task_id, made_available_on, court from court_notices where id=?", noticeId);
        if (n.get("review_task_id") != null) {
            store.write("update tasks set completed_at=now(), title=left('[Cancelada no DJEN] ' || title, 180) where id=? and completed_at is null",
                n.get("review_task_id"));
        }
        if (n.get("case_id") != null) {
            store.insert("insert into updates(case_id,description,shared) values(?,?,false)", n.get("case_id"),
                "Intimação no DJEN (" + n.get("court") + ", disponibilizada em " + BR.format(((java.sql.Date) n.get("made_available_on")).toLocalDate())
                    + ") foi cancelada pelo tribunal" + (reason.isBlank() ? "." : ". Motivo: " + reason + "."));
        }
        store.audit(actor, "Intimação cancelada no DJEN", "Intimação", noticeId);
    }

    /**
     * Processo cadastrado (ou com o CNJ corrigido) depois de a intimação chegar: vincula as pendentes sem processo
     * com o mesmo número, criando o andamento e a tarefa de análise como na importação.
     */
    int attachPending(long caseId, String cnj, Account actor) {
        if (cnj == null || cnj.isBlank()) return 0;
        var orphans = store.rows("""
            select id from court_notices where cnj=? and case_id is null and status='Pendente' and not cancelled order by id for update
            """, cnj);
        orphans.forEach(n -> attach(((Number) n.get("id")).longValue(), caseId, actor));
        return orphans.size();
    }

    /** Vincula ao processo: andamento interno, tarefa de análise na agenda e auditoria. */
    private void attach(long noticeId, long caseId, Account actor) {
        Map<String, Object> n = store.row("select * from court_notices where id=?", noticeId);
        LocalDate published = ((java.sql.Date) n.get("published_on")).toLocalDate();
        LocalDate starts = ((java.sql.Date) n.get("term_starts_on")).toLocalDate();
        LocalDate available = ((java.sql.Date) n.get("made_available_on")).toLocalDate();
        String where = join(" · ", (String) n.get("court"), (String) n.get("organ"));
        String body = (String) n.get("body");
        store.insert("insert into updates(case_id,description,shared) values(?,?,false)", caseId,
            "Intimação no DJEN (" + where + "). Disponibilizada em " + BR.format(available) + ", publicada em "
                + BR.format(published) + "; prazo começa a contar em " + BR.format(starts) + "."
                + (body.isBlank() ? "" : "\n\n" + (body.length() > 3500 ? body.substring(0, 3500) + "…" : body)));
        long task = store.insert("insert into tasks(case_id,title,due_on,kind) values(?,?,?,'Tarefa')", caseId,
            limit("Analisar intimação do DJEN · " + where, 180), published);
        store.write("update court_notices set case_id=?, review_task_id=? where id=?", caseId, task, noticeId);
        // Responsável suspenso: o aviso vai para a administração, para a intimação não ficar sem ninguém (A-02).
        store.rows("""
            select a.email,c.title from cases c join accounts a on a.id in (c.owner_id, c.backup_id) where c.id=? and a.enabled and a.notify_email
            union
            select a.email,c.title from cases c join accounts o on o.id=c.owner_id, accounts a
            where c.id=? and not o.enabled and a.role='ADMIN' and a.enabled and a.notify_email
            """, caseId, caseId).forEach(owner -> mail.queue((String) owner.get("email"), "Nova intimação no DJEN · " + owner.get("title"),
            "Chegou uma intimação no processo " + owner.get("title") + " (" + n.get("cnj") + ").\n\n"
                + where + "\nDisponibilizada em " + BR.format(available) + " · publicada em " + BR.format(published)
                + "\nO prazo começa a contar em " + BR.format(starts) + ".\n\n"
                + (body.isBlank() ? "" : (body.length() > 1500 ? body.substring(0, 1500) + "…" : body) + "\n\n")
                + "Analise e lance o prazo em: " + mail.link("/")));
        store.audit(actor, "Intimação vinculada ao processo", "Intimação", noticeId);
    }

    // ---------- tratamento ----------

    record Link(long caseId) {}

    @PutMapping("/intimacoes/{id}/vinculo")
    @Transactional
    void link(Principal principal, @PathVariable long id, @RequestBody Link input) {
        Account a = legal(principal);
        Map<String, Object> n = notice(a, id);
        if (n.get("case_id") != null) throw bad("Essa intimação já está vinculada a um processo.");
        Map<String, Object> target = store.accessibleCase(a, input.caseId());
        String cnj = (String) n.get("cnj");
        if (((String) target.get("cnj")).isBlank()) {
            if (!store.rows("select id from cases where cnj=?", cnj).isEmpty()) throw bad("Outro processo já usa esse número CNJ.");
            store.write("update cases set cnj=? where id=?", cnj, input.caseId());
        } else if (!target.get("cnj").equals(cnj)) {
            throw bad("O processo escolhido tem outro número CNJ (" + target.get("cnj") + ").");
        }
        attach(id, input.caseId(), a);
    }

    record Handling(String action, Integer days, String counting, String title, String notes) {}

    @PutMapping("/intimacoes/{id}/tratamento")
    @Transactional
    Map<String, Object> handle(Principal principal, @PathVariable long id, @RequestBody Handling input) {
        Account a = legal(principal);
        Map<String, Object> n = notice(a, id);
        if (!"Pendente".equals(n.get("status"))) throw bad("Essa intimação já foi tratada.");
        // Vinculada a processo: só o responsável (ou o ADMIN) dá ciência, lança o prazo ou descarta (B2).
        if (n.get("case_id") != null && !a.is("ADMIN")
            && store.rows("select id from cases where id=? and ?=any(array[owner_id,backup_id])", n.get("case_id"), a.id()).isEmpty()) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,
                "Só o responsável pelo processo ou a administração pode tratar esta intimação.");
        }
        String action = choice(input.action(), "prazo", "ciente", "descartar");
        String notes = optional(input.notes(), 2000);
        Map<String, Object> result = new LinkedHashMap<>();
        Long deadlineTask = null;
        if ("prazo".equals(action)) {
            if (n.get("case_id") == null) throw bad("Vincule a intimação a um processo antes de lançar o prazo.");
            LocalDate due = deadline(n, input.days(), input.counting());
            String title = optional(input.title(), 180);
            if (title.isBlank()) title = limit("Prazo: " + join(" · ", (String) n.get("notice_type"), (String) n.get("cnj")), 180);
            deadlineTask = store.insert("insert into tasks(case_id,title,due_on,kind) values(?,?,?,'Prazo')", n.get("case_id"), title, due);
            store.audit(a, "Prazo lançado a partir de intimação", "Agenda", deadlineTask);
            result.put("deadline", due);
        }
        if (n.get("review_task_id") != null) {
            store.write("update tasks set completed_at=now(),completed_by=? where id=? and completed_at is null", a.id(), n.get("review_task_id"));
        }
        store.write("""
            update court_notices set status=?, deadline_task_id=?, handled_by=?, handled_at=now(), handling_notes=? where id=?
            """, "descartar".equals(action) ? "Descartada" : "Tratada", deadlineTask, a.id(), notes, id);
        store.audit(a, "descartar".equals(action) ? "Intimação descartada" : "Intimação tratada", "Intimação", id);
        return result;
    }

    @GetMapping("/intimacoes/{id}/prazo")
    Map<String, Object> preview(Principal principal, @PathVariable long id, @RequestParam Integer dias, @RequestParam String contagem) {
        Account a = legal(principal);
        return Map.of("deadline", deadline(notice(a, id, false), dias, contagem));
    }

    /** Atalho do formulário de prazo: "+N dias úteis" a partir de hoje, pelo mesmo calendário forense das intimações. */
    @GetMapping("/prazos/uteis")
    Map<String, Object> businessDays(Principal principal, @RequestParam int dias) {
        legal(principal);
        if (dias < 1 || dias > 365) throw bad("Informe o prazo em dias (1 a 365).");
        var calendar = deadlines.calendar();
        LocalDate start = calendar.nextBusinessDay(LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo")));
        return Map.of("deadline", calendar.deadline(start, dias, true));
    }

    private LocalDate deadline(Map<String, Object> n, Integer days, String counting) {
        if (days == null || days < 1 || days > 365) throw bad("Informe o prazo em dias (1 a 365).");
        boolean business = "uteis".equals(choice(counting, "uteis", "corridos"));
        return deadlines.calendar().deadline(((java.sql.Date) n.get("term_starts_on")).toLocalDate(), days, business);
    }

    // ---------- feriados ----------

    record Holiday(LocalDate day, String description) {}

    @PostMapping("/feriados")
    @Transactional
    void holiday(Principal principal, @RequestBody Holiday input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        if (input.day() == null) throw bad("Informe a data.");
        String description = required(input.description(), 120);
        store.write("insert into holidays(day,description) values(?,?) on conflict(day) do update set description=excluded.description",
            input.day(), description);
        store.audit(a, limit("Feriado/suspensão incluído: " + BR.format(input.day()) + " · " + description, 300), "Feriado", dayKey(input.day()));
    }

    /** A trilha de auditoria guarda o dia como número (AAAAMMDD). */
    private static long dayKey(LocalDate day) {
        return day.getYear() * 10000L + day.getMonthValue() * 100L + day.getDayOfMonth();
    }

    @DeleteMapping("/feriados/{day}")
    @Transactional
    void removeHoliday(Principal principal, @PathVariable LocalDate day) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        var removed = store.rows("delete from holidays where day=? returning description", day);
        if (!removed.isEmpty()) {
            store.audit(a, limit("Feriado/suspensão removido: " + BR.format(day) + " · " + removed.getFirst().get("description"), 300),
                "Feriado", dayKey(day));
        }
    }

    // ---------- apoio ----------

    private Account legal(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        return a;
    }

    private Map<String, Object> monitorFor(Account a, long id) {
        return store.row("select * from oab_monitors where id=? and (? or account_id=?)", id, a.is("ADMIN"), a.id());
    }

    private Map<String, Object> notice(Account a, long id) {
        return notice(a, id, true);
    }

    private Map<String, Object> notice(Account a, long id, boolean lock) {
        return store.row("""
            select n.* from court_notices n
            left join oab_monitors m on m.id=n.monitor_id left join cases c on c.id=n.case_id
            where n.id=? and (? or m.account_id=? or ?=any(array[c.owner_id,c.backup_id]))
            """ + (lock ? " for update of n" : ""), id, a.is("ADMIN"), a.id(), a.id());
    }

    private static boolean hasValue(JsonNode node) {
        return !node.isMissingNode() && !node.isNull() && !node.asText("").isBlank();
    }

    private static String text(JsonNode node, String field, int max) {
        return limit(node.path(field).asText("").strip(), max);
    }

    private static String limit(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static String join(String separator, String... parts) {
        return java.util.Arrays.stream(parts).filter(p -> p != null && !p.isBlank()).collect(Collectors.joining(separator));
    }

    private static String polo(String code) {
        return switch (code) {
            case "A" -> "polo ativo";
            case "P" -> "polo passivo";
            default -> code;
        };
    }

    private static String names(JsonNode array, java.util.function.Function<JsonNode, String> format) {
        if (!array.isArray()) return "";
        return limit(StreamSupport.stream(array.spliterator(), false).map(format).filter(s -> !s.isBlank())
            .distinct().collect(Collectors.joining("; ")), 2000);
    }

    private static String link(String value) {
        String text = value.strip();
        return text.matches("(?i)https?://[^\\s\"<>]{1,500}") ? text : "";
    }

    static String plain(String html) {
        String text = html.replaceAll("(?i)<br\\s*/?>|</p>|</div>|</li>|</tr>", "\n").replaceAll("<[^>]*>", " ");
        text = HtmlUtils.htmlUnescape(text).replace(' ', ' ');
        text = text.replaceAll("[ \\t\\x0B\\f\\r]+", " ").replaceAll(" *\n *", "\n").replaceAll("\n{3,}", "\n\n").strip();
        return limit(text, 20000);
    }
}
