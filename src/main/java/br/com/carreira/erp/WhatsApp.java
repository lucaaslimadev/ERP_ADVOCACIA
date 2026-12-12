package br.com.carreira.erp;

import static br.com.carreira.erp.JsonHttp.text;
import static br.com.carreira.erp.Store.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * WhatsApp pela API oficial da Meta (WhatsApp Cloud API). Avisos ao cliente usam modelos aprovados pela Meta;
 * mensagens recebidas viram atendimento (cliente) ou oportunidade (contato novo). Só envia a quem autorizou.
 */
@RestController
class WhatsApp {
    private static final Logger LOG = Logger.getLogger(WhatsApp.class.getName());
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final Store store;
    private final ObjectMapper json;
    private final String token;
    private final String phoneId;
    private final String baseUrl;
    private final String verifyToken;
    private final String appSecret;
    private final String hearingTemplate;
    private final String invoiceTemplate;
    private final String updateTemplate;
    private final String language;
    private final String portalUrl;

    WhatsApp(Store store, ObjectMapper json,
             @Value("${WHATSAPP_TOKEN:}") String token,
             @Value("${WHATSAPP_PHONE_ID:}") String phoneId,
             @Value("${WHATSAPP_URL:https://graph.facebook.com/v21.0}") String baseUrl,
             @Value("${WHATSAPP_VERIFY_TOKEN:}") String verifyToken,
             @Value("${WHATSAPP_APP_SECRET:}") String appSecret,
             @Value("${WHATSAPP_MODELO_AUDIENCIA:lembrete_audiencia}") String hearingTemplate,
             @Value("${WHATSAPP_MODELO_PARCELA:lembrete_parcela}") String invoiceTemplate,
             @Value("${WHATSAPP_MODELO_ANDAMENTO:novidade_processo}") String updateTemplate,
             @Value("${WHATSAPP_IDIOMA:pt_BR}") String language,
             @Value("${PUBLIC_BASE_URL:http://localhost:4201}") String publicBase) {
        this.store = store;
        this.json = json;
        this.token = token.strip();
        this.phoneId = phoneId.strip();
        this.baseUrl = baseUrl.replaceFirst("/+$", "");
        this.verifyToken = verifyToken.strip();
        this.appSecret = appSecret.strip();
        this.hearingTemplate = hearingTemplate;
        this.invoiceTemplate = invoiceTemplate;
        this.updateTemplate = updateTemplate;
        this.language = language;
        this.portalUrl = publicBase.replaceFirst("/+$", "") + "/portal/";
    }

    boolean configured() {
        return !token.isEmpty() && !phoneId.isEmpty();
    }

    Map<String, Object> status() {
        return Map.of("configured", configured(), "inbound", !verifyToken.isEmpty() && !appSecret.isEmpty(),
            "templates", List.of(hearingTemplate, invoiceTemplate, updateTemplate));
    }

    /** Número no formato internacional sem símbolos (55 + DDD + número) ou vazio se inválido. */
    static String phone(Object raw) {
        String digits = JsonHttp.digits(raw);
        if (digits.startsWith("55") && digits.length() >= 12) return digits;
        if (digits.length() == 10 || digits.length() == 11) return "55" + digits;
        return "";
    }

    /** Compara números ignorando o 55 e o nono dígito (a Meta às vezes envia sem ele). */
    static String key(Object raw) {
        String digits = JsonHttp.digits(raw);
        if (digits.startsWith("55") && digits.length() >= 12) digits = digits.substring(2);
        if (digits.length() == 11) digits = digits.substring(0, 2) + digits.substring(3);
        return digits;
    }

    boolean queue(Long clientId, Object rawPhone, String template, List<String> params, String summary, String dedupe) {
        String phone = phone(rawPhone);
        if (!configured() || phone.isEmpty()) return false;
        return store.write("""
            insert into whatsapp_outbox(client_id,phone,template,params,summary,dedupe_key) values(?,?,?,?,?,?)
            on conflict (dedupe_key) do nothing
            """, clientId, phone, template, params.toArray(String[]::new), Mail.limit(summary, 300), dedupe) == 1;
    }

    @Scheduled(fixedDelayString = "${WHATSAPP_ENVIO_INTERVALO_MS:60000}", initialDelay = 25000)
    void deliver() {
        if (!configured()) return;
        queueSharedUpdates();
        for (Map<String, Object> m : store.rows("""
                select id,phone,template,params from whatsapp_outbox
                where sent_at is null and attempts < 6 and next_attempt_at <= now() order by id limit 30
                """)) {
            long id = ((Number) m.get("id")).longValue();
            try {
                String[] params = (String[]) ((java.sql.Array) m.get("params")).getArray();
                List<Map<String, Object>> parameters = new ArrayList<>();
                for (String p : params) parameters.add(Map.of("type", "text", "text", p));
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("messaging_product", "whatsapp");
                body.put("to", m.get("phone"));
                body.put("type", "template");
                body.put("template", Map.of("name", m.get("template"), "language", Map.of("code", language),
                    "components", List.of(Map.of("type", "body", "parameters", parameters))));
                JsonNode result = send(body);
                store.write("update whatsapp_outbox set sent_at=now(),attempts=attempts+1,last_error=null,external_id=? where id=?",
                    result.path("messages").path(0).path("id").asText(null), id);
            } catch (Exception error) {
                String reason = error instanceof ResponseStatusException r ? r.getReason() : String.valueOf(error.getMessage());
                LOG.log(Level.WARNING, "Falha ao enviar WhatsApp " + id + ": " + reason);
                store.write("""
                    update whatsapp_outbox set attempts=attempts+1, next_attempt_at=now() + interval '5 minutes' * (attempts+1),
                        last_error=? where id=?
                    """, Mail.limit(reason, 300), id);
            }
        }
    }

    /**
     * Lembretes: audiência no dia seguinte e parcela nos 3 dias antes do vencimento e no dia. Roda de hora em hora
     * no horário comercial e cada lembrete sai uma vez só (chave por etapa). Assim, se o app estava fora às 8h,
     * o lembrete sai na execução seguinte em vez de se perder (auditoria F8).
     */
    @Scheduled(cron = "${WHATSAPP_LEMBRETES_CRON:0 0 8-18 * * *}", zone = "America/Sao_Paulo")
    void reminders() {
        if (!configured()) return;
        LocalDate today = Notices.today();
        for (Map<String, Object> t : store.rows("""
                select t.id,t.due_on,t.due_time,t.location,c.title,p.id as client_id,p.name,p.phone from tasks t
                join cases c on c.id=t.case_id join clients p on p.id=c.client_id
                where t.kind='Audiência' and t.completed_at is null and t.due_on between ?::date and ?::date + 1 and p.whatsapp_optin
                  and (t.due_on > ?::date or t.due_time is null or t.due_time > (now() at time zone 'America/Sao_Paulo')::time)
                """, today, today, today)) {
            String time = t.get("due_time") == null ? "horário a confirmar" : String.valueOf(t.get("due_time")).substring(0, 5);
            queue(id(t.get("client_id")), t.get("phone"), hearingTemplate,
                List.of(first(t.get("name")), DAY.format(date(t.get("due_on"))), time,
                    t.get("location") == null || t.get("location").toString().isBlank() ? "a confirmar com o escritório" : t.get("location").toString()),
                "Lembrete de audiência: " + t.get("title"), "aud-" + t.get("id") + "-" + t.get("due_on"));
        }
        for (Map<String, Object> i : store.rows("""
                select b.id,b.amount-b.paid as balance,b.due_on,b.payment_url,p.id as client_id,p.name,p.phone from invoice_balances b
                join clients p on p.id=b.client_id where b.amount > b.paid and p.whatsapp_optin and b.due_on between ?::date and ?::date + 3
                """, today, today)) {
            String stage = date(i.get("due_on")).isEqual(today) ? "dia" : "antes";
            String link = i.get("payment_url") == null ? portalUrl : i.get("payment_url").toString();
            queue(id(i.get("client_id")), i.get("phone"), invoiceTemplate,
                List.of(first(i.get("name")), money((BigDecimal) i.get("balance")), DAY.format(date(i.get("due_on"))), link),
                "Lembrete de parcela de " + money((BigDecimal) i.get("balance")), "parc-" + i.get("id") + "-" + i.get("due_on") + "-" + stage);
        }
    }

    /** Aviso de novidade quando a equipe compartilha um andamento com o cliente (no máximo um por processo por dia). */
    void queueSharedUpdates() {
        for (Map<String, Object> u : store.rows("""
                select distinct on (c.id) c.id as case_id,c.title,p.id as client_id,p.name,p.phone from updates u
                join cases c on c.id=u.case_id join clients p on p.id=c.client_id
                where u.shared and c.shared and p.whatsapp_optin and u.created_at > now() - interval '2 hours'
                """)) {
            queue(id(u.get("client_id")), u.get("phone"), updateTemplate, List.of(first(u.get("name")), u.get("title").toString()),
                "Novidade no processo " + u.get("title"), "and-" + u.get("case_id") + "-" + Notices.today());
        }
    }

    record OptIn(boolean optin) {}

    @PutMapping("/api/clients/{id}/whatsapp")
    @Transactional
    void optIn(Principal principal, @PathVariable long id, @RequestBody OptIn input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO", "FINANCEIRO");
        Map<String, Object> client = store.row("""
            select phone from clients c where c.id=? and (? or c.owner_id=? or exists(select 1 from cases ca where ca.client_id=c.id and ?=any(array[ca.owner_id,ca.backup_id])))
            """, id, a.is("ADMIN", "FINANCEIRO"), a.id(), a.id());
        if (input.optin() && phone(client.get("phone")).isEmpty()) throw bad("Cadastre o celular do cliente com DDD.");
        store.write("update clients set whatsapp_optin=? where id=?", input.optin(), id);
        store.audit(a, input.optin() ? "Cliente autorizou avisos pelo WhatsApp" : "Avisos pelo WhatsApp desativados", "Cliente", id);
    }

    @GetMapping("/api/whatsapp/mensagens")
    Map<String, Object> messages(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        return Map.of(
            "sent", store.rows("""
                select o.id,o.summary,o.template,o.created_at,o.sent_at,o.attempts,o.last_error,c.name as client from whatsapp_outbox o
                left join clients c on c.id=o.client_id order by o.id desc limit 40
                """),
            "received", store.rows("""
                select w.id,w.phone,w.sender_name,w.body,w.received_at,c.name as client,w.request_id,w.lead_id from whatsapp_inbound w
                left join clients c on c.id=w.client_id order by w.id desc limit 40
                """));
    }

    record Reply(String text) {}

    /** Resposta livre: a Meta só permite dentro de 24 horas da última mensagem do cliente. */
    @PostMapping("/api/support/{id}/whatsapp")
    @Transactional
    void reply(Principal principal, @PathVariable long id, @RequestBody Reply input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        // Só quem enxerga o atendimento responde por ele (mesma regra da lista de solicitações; auditoria B4).
        store.row("""
            select r.id from client_requests r join clients c on c.id=r.client_id
            where r.id=? and (? or c.owner_id=? or exists(select 1 from cases ca where ca.client_id=c.id and ?=any(array[ca.owner_id,ca.backup_id])))
            """, id, a.is("ADMIN"), a.id(), a.id());
        if (!configured()) throw bad("O WhatsApp ainda não foi configurado.");
        List<Map<String, Object>> last = store.rows("""
            select phone, received_at > now() - interval '24 hours' as open from whatsapp_inbound where request_id=? order by id desc limit 1
            """, id);
        if (last.isEmpty()) throw bad("Esta solicitação não veio pelo WhatsApp.");
        if (!Boolean.TRUE.equals(last.get(0).get("open"))) {
            throw bad("Passaram 24 horas da última mensagem do cliente. A Meta só permite responder com modelo aprovado.");
        }
        String text = required(input.text(), 4000);
        send(Map.of("messaging_product", "whatsapp", "to", last.get(0).get("phone"), "type", "text", "text", Map.of("body", text)));
        store.write("""
            update client_requests set reply=case when reply='' then ? else reply || E'\\n\\n' || ? end,
                status='Respondida', updated_at=now() where id=?
            """, text, text, id);
        store.audit(a, "Resposta enviada pelo WhatsApp", "Solicitação", id);
    }

    @GetMapping("/api/public/webhooks/whatsapp")
    ResponseEntity<String> verify(@RequestParam(name = "hub.mode", required = false) String mode,
                                  @RequestParam(name = "hub.verify_token", required = false) String verify,
                                  @RequestParam(name = "hub.challenge", required = false) String challenge) {
        if ("subscribe".equals(mode) && !verifyToken.isEmpty() && verifyToken.equals(verify) && challenge != null) {
            return ResponseEntity.ok(challenge);
        }
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("");
    }

    @PostMapping("/api/public/webhooks/whatsapp")
    @Transactional
    Map<String, String> inbound(@RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
                                @RequestBody String raw) throws Exception {
        if (appSecret.isEmpty() || signature == null || !MessageDigest.isEqual(signature.getBytes(StandardCharsets.UTF_8),
                ("sha256=" + hmac(raw)).getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Assinatura inválida.");
        }
        JsonNode root = json.readTree(raw);
        for (JsonNode entry : root.path("entry")) {
            for (JsonNode change : entry.path("changes")) {
                JsonNode value = change.path("value");
                Map<String, String> names = new LinkedHashMap<>();
                value.path("contacts").forEach(c -> names.put(c.path("wa_id").asText(), c.path("profile").path("name").asText("")));
                for (JsonNode message : value.path("messages")) receive(message, names.getOrDefault(message.path("from").asText(), ""));
                for (JsonNode status : value.path("statuses")) {
                    if ("failed".equals(status.path("status").asText())) {
                        store.write("update whatsapp_outbox set last_error=? where external_id=?",
                            Mail.limit(status.path("errors").path(0).path("title").asText("Falha na entrega"), 300), status.path("id").asText());
                    }
                }
            }
        }
        return Map.of("status", "ok");
    }

    private void receive(JsonNode message, String name) {
        String external = text(message, "id");
        String from = text(message, "from");
        if (external == null || from == null) return;
        String body = switch (message.path("type").asText()) {
            case "text" -> message.path("text").path("body").asText();
            case "button" -> message.path("button").path("text").asText();
            case "interactive" -> message.path("interactive").path("button_reply").path("title").asText("(resposta interativa)");
            default -> "(" + message.path("type").asText("mensagem") + " recebida pelo WhatsApp; abra o aplicativo para ver)";
        };
        if (store.write("insert into whatsapp_inbound(external_id,phone,sender_name,body) values(?,?,?,?) on conflict (external_id) do nothing",
                external, from, Mail.limit(name, 160), Mail.limit(body, 4000)) != 1) return;
        String key = key(from);
        Map<String, Object> client = null;
        for (Map<String, Object> c : store.rows("select id,name,phone from clients where phone is not null and phone<>''")) {
            if (!key.isEmpty() && key.equals(key(c.get("phone")))) {
                client = c;
                break;
            }
        }
        if (client != null) {
            long clientId = id(client.get("id"));
            List<Map<String, Object>> open = store.rows("""
                select id from client_requests where client_id=? and subject='Mensagem pelo WhatsApp' and status in ('Recebida','Em atendimento')
                  and created_at > now() - interval '3 days' order by id desc limit 1
                """, clientId);
            long request;
            if (open.isEmpty()) {
                request = store.insert("insert into client_requests(client_id,subject,message) values(?,'Mensagem pelo WhatsApp',?)", clientId, body);
            } else {
                request = id(open.get(0).get("id"));
                store.write("update client_requests set message=message || E'\\n\\n' || ?, updated_at=now() where id=?", body, request);
            }
            store.write("update whatsapp_inbound set client_id=?,request_id=? where external_id=?", clientId, request, external);
            store.audit(null, "Mensagem recebida pelo WhatsApp", "Solicitação", request);
        } else {
            List<Map<String, Object>> lead = store.rows("select id from leads where source='WhatsApp' and phone=? order by id desc limit 1", from);
            long leadId;
            if (lead.isEmpty()) {
                leadId = store.insert("insert into leads(name,email,phone,source,message) values(?,'',?,'WhatsApp',?)",
                    name.isBlank() ? "Contato +" + from : Mail.limit(name, 160), from, body);
            } else {
                leadId = id(lead.get(0).get("id"));
                store.write("update leads set message=message || E'\\n\\n' || ? where id=?", body, leadId);
            }
            store.write("update whatsapp_inbound set lead_id=? where external_id=?", leadId, external);
            store.audit(null, "Contato novo pelo WhatsApp", "Interessado", leadId);
        }
    }

    private JsonNode send(Object body) {
        return JsonHttp.call(json, "WhatsApp", "POST", baseUrl + "/" + phoneId + "/messages",
            Map.of("Authorization", "Bearer " + token), body);
    }

    private String hmac(String raw) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(raw.getBytes(StandardCharsets.UTF_8)));
    }

    private static String first(Object name) {
        return name == null ? "" : name.toString().strip().split("\\s+")[0];
    }

    private static String money(BigDecimal value) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(value).replace(' ', ' ');
    }

    private static LocalDate date(Object value) {
        return value instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) value;
    }

    private static long id(Object value) {
        return ((Number) value).longValue();
    }
}
