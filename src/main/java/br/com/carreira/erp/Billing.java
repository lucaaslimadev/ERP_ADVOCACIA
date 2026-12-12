package br.com.carreira.erp;

import static br.com.carreira.erp.JsonHttp.text;
import static br.com.carreira.erp.Store.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Cobrança automática pelo Asaas: boleto e Pix na mesma cobrança (o cliente escolhe), baixa automática pelo
 * webhook e emissão da nota fiscal de serviço (NFS-e). Sem ASAAS_API_KEY a tela continua com a baixa manual.
 */
@RestController
class Billing {
    private static final Logger LOG = Logger.getLogger(Billing.class.getName());
    private final Store store;
    private final ObjectMapper json;
    private final String apiKey;
    private final String baseUrl;
    private final String webhookToken;
    private final String serviceCode;
    private final String serviceName;
    private final BigDecimal iss;
    private final boolean automaticNote;
    private final org.springframework.transaction.support.TransactionTemplate transaction;

    Billing(Store store, ObjectMapper json, org.springframework.transaction.PlatformTransactionManager manager,
            @Value("${ASAAS_API_KEY:}") String apiKey,
            @Value("${ASAAS_URL:https://sandbox.asaas.com/api/v3}") String baseUrl,
            @Value("${ASAAS_WEBHOOK_TOKEN:}") String webhookToken,
            @Value("${NFSE_SERVICO_CODIGO:}") String serviceCode,
            @Value("${NFSE_SERVICO_NOME:Serviços advocatícios}") String serviceName,
            @Value("${NFSE_ISS:0}") BigDecimal iss,
            @Value("${NFSE_AUTOMATICA:false}") boolean automaticNote) {
        this.store = store;
        this.json = json;
        this.apiKey = apiKey.strip();
        this.baseUrl = baseUrl.replaceFirst("/+$", "");
        this.webhookToken = webhookToken.strip();
        this.serviceCode = serviceCode.strip();
        this.serviceName = serviceName.strip();
        this.iss = iss;
        this.automaticNote = automaticNote;
        this.transaction = new org.springframework.transaction.support.TransactionTemplate(manager);
    }

    boolean configured() {
        return !apiKey.isEmpty();
    }

    boolean notesConfigured() {
        return configured() && !serviceCode.isEmpty();
    }

    Map<String, Object> status() {
        return Map.of("configured", configured(), "sandbox", baseUrl.contains("sandbox") || baseUrl.contains("localhost"), "notes", notesConfigured(),
            "automaticNote", automaticNote && notesConfigured());
    }

    @GetMapping("/api/invoices/{id}/cobranca")
    Map<String, Object> detail(Principal principal, @PathVariable long id) {
        finance(principal);
        Map<String, Object> result = new LinkedHashMap<>(store.row("""
            select id,charge_id,charge_status,payment_url,boleto_url,pix_payload,pix_image from invoices where id=?
            """, id));
        result.put("notes", store.rows("select * from fiscal_notes where invoice_id=? order by id desc", id));
        result.put("integration", status());
        return result;
    }

    @PostMapping("/api/invoices/{id}/cobranca")
    Map<String, Object> charge(Principal principal, @PathVariable long id) {
        Account a = finance(principal);
        createCharge(id);
        store.audit(a, "Cobrança gerada no Asaas", "Parcela", id);
        return detail(principal, id);
    }

    /** Gera boleto/Pix para todas as parcelas em aberto de um contrato ativo que ainda não têm cobrança. */
    @PostMapping("/api/contracts/{id}/cobrancas")
    Map<String, Object> chargeContract(Principal principal, @PathVariable long id) {
        Account a = finance(principal);
        requireConfigured();
        store.row("select id from contracts where id=? and status='Ativo'", id);
        List<Map<String, Object>> open = store.rows("""
            select id from invoice_balances where contract_id=? and charge_id is null and amount > paid order by installment
            """, id);
        int created = 0;
        for (Map<String, Object> invoice : open) {
            createCharge(((Number) invoice.get("id")).longValue());
            created++;
        }
        if (created > 0) store.audit(a, "Cobranças geradas no Asaas (" + created + ")", "Contrato", id);
        return Map.of("created", created);
    }

    @DeleteMapping("/api/invoices/{id}/cobranca")
    void cancel(Principal principal, @PathVariable long id) {
        Account a = finance(principal);
        requireConfigured();
        Map<String, Object> invoice = store.row("select charge_id from invoices where id=?", id);
        String charge = (String) invoice.get("charge_id");
        if (charge == null) throw bad("Esta parcela não tem cobrança no Asaas.");
        asaas("DELETE", "/payments/" + charge, null);
        store.write("""
            update invoices set payment_url=null,charge_id=null,charge_status=null,boleto_url=null,pix_payload=null,pix_image=null where id=?
            """, id);
        store.audit(a, "Cobrança cancelada no Asaas", "Parcela", id);
    }

    @PostMapping("/api/invoices/{id}/nota")
    Map<String, Object> note(Principal principal, @PathVariable long id) {
        Account a = finance(principal);
        long note = issueNote(id, a.id());
        store.audit(a, "Nota fiscal solicitada", "Nota fiscal", note);
        return detail(principal, id);
    }

    /**
     * Gera a cobrança com a parcela travada no banco: um segundo clique (ou outra aba) espera e recebe "já tem
     * cobrança". Antes de criar, procura no Asaas uma cobrança em aberto com a mesma referência, que fica de uma
     * tentativa anterior interrompida depois do POST (auditoria F2/F10).
     */
    void createCharge(long invoiceId) {
        requireConfigured();
        transaction.executeWithoutResult(status -> createLocked(invoiceId));
    }

    private void createLocked(long invoiceId) {
        store.row("select id from invoices where id=? for update", invoiceId);
        Map<String, Object> invoice = store.row("""
            select b.*, c.name, c.document, c.email, c.phone, c.asaas_customer_id from invoice_balances b
            join clients c on c.id=b.client_id where b.id=?
            """, invoiceId);
        if (invoice.get("charge_id") != null) throw bad("Esta parcela já tem cobrança gerada.");
        BigDecimal balance = ((BigDecimal) invoice.get("amount")).subtract((BigDecimal) invoice.get("paid"));
        if (balance.signum() <= 0) throw bad("A parcela já está quitada.");
        String customer = customer(invoice);
        LocalDate due = ((java.sql.Date) invoice.get("due_on")).toLocalDate();
        if (due.isBefore(Notices.today())) due = Notices.today();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customer", customer);
        body.put("billingType", "UNDEFINED");
        body.put("value", balance);
        body.put("dueDate", due.toString());
        body.put("description", Mail.limit(invoice.get("description") + " · parcela " + invoice.get("installment"), 500));
        body.put("externalReference", "parcela-" + invoiceId);
        JsonNode payment = openCharge("parcela-" + invoiceId, balance);
        if (payment == null) payment = asaas("POST", "/payments", body);
        String chargeId = text(payment, "id");
        String pixPayload = null;
        String pixImage = null;
        try {
            JsonNode pix = asaas("GET", "/payments/" + chargeId + "/pixQrCode", null);
            pixPayload = text(pix, "payload");
            pixImage = text(pix, "encodedImage");
        } catch (ResponseStatusException e) {
            LOG.log(Level.INFO, "QR Code Pix indisponível para " + chargeId + ": " + e.getReason());
        }
        store.write("""
            update invoices set charge_id=?,charge_status=?,payment_url=?,boleto_url=?,pix_payload=?,pix_image=? where id=?
            """, chargeId, text(payment, "status"), text(payment, "invoiceUrl"), text(payment, "bankSlipUrl"), pixPayload, pixImage, invoiceId);
    }

    /** Cobrança em aberto no Asaas com a referência e o valor da parcela, se houver. */
    private JsonNode openCharge(String reference, BigDecimal value) {
        JsonNode list = asaas("GET", "/payments?externalReference=" + reference + "&limit=20", null);
        for (JsonNode p : list.path("data")) {
            boolean open = List.of("PENDING", "OVERDUE").contains(p.path("status").asText());
            if (open && !p.path("deleted").asBoolean(false) && p.path("value").decimalValue().compareTo(value) == 0) return p;
        }
        return null;
    }

    private String customer(Map<String, Object> invoice) {
        String existing = (String) invoice.get("asaas_customer_id");
        if (existing != null) return existing;
        String document = JsonHttp.digits(invoice.get("document"));
        if (document.length() != 11 && document.length() != 14) {
            throw bad("Cadastre o CPF ou CNPJ do cliente antes de gerar a cobrança.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", invoice.get("name"));
        body.put("cpfCnpj", document);
        if (invoice.get("email") != null && !invoice.get("email").toString().isBlank()) body.put("email", invoice.get("email"));
        String phone = JsonHttp.digits(invoice.get("phone"));
        if (phone.length() >= 10) body.put("mobilePhone", phone.length() > 11 && phone.startsWith("55") ? phone.substring(2) : phone);
        body.put("externalReference", "cliente-" + invoice.get("client_id"));
        String id = text(asaas("POST", "/customers", body), "id");
        store.write("update clients set asaas_customer_id=? where id=?", id, invoice.get("client_id"));
        return id;
    }

    long issueNote(long invoiceId, Long accountId) {
        if (!notesConfigured()) throw bad("Configure o código do serviço municipal (NFSE_SERVICO_CODIGO) para emitir notas.");
        Map<String, Object> invoice = store.row("""
            select b.*, c.asaas_customer_id, k.title as case_title from invoice_balances b join clients c on c.id=b.client_id
            left join cases k on k.id=b.case_id where b.id=?
            """, invoiceId);
        if (!store.rows("select id from fiscal_notes where invoice_id=? and status not in ('Cancelada','Erro')", invoiceId).isEmpty()) {
            throw bad("Já existe nota fiscal para esta parcela.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (invoice.get("charge_id") != null) body.put("payment", invoice.get("charge_id"));
        else body.put("customer", customer(store.row("""
            select b.client_id, c.name, c.document, c.email, c.phone, c.asaas_customer_id from invoice_balances b
            join clients c on c.id=b.client_id where b.id=?
            """, invoiceId)));
        body.put("serviceDescription", Mail.limit("Honorários advocatícios: " + invoice.get("description")
            + (invoice.get("case_title") == null ? "" : " (" + invoice.get("case_title") + ")") + ", parcela " + invoice.get("installment"), 900));
        body.put("observations", "Nota emitida pelo ERP do escritório.");
        body.put("value", invoice.get("amount"));
        body.put("deductions", 0);
        body.put("effectiveDate", Notices.today().toString());
        body.put("municipalServiceCode", serviceCode);
        body.put("municipalServiceName", serviceName);
        body.put("taxes", Map.of("retainIss", false, "iss", iss, "cofins", 0, "csll", 0, "inss", 0, "ir", 0, "pis", 0));
        JsonNode note = asaas("POST", "/invoices", body);
        return store.insert("""
            insert into fiscal_notes(invoice_id,external_id,status,number,pdf_url,xml_url,created_by) values(?,?,?,?,?,?,?)
            """, invoiceId, text(note, "id"), status(text(note, "status")), text(note, "number"), text(note, "pdfUrl"), text(note, "xmlUrl"), accountId);
    }

    /** Avisos do Asaas: pagamento recebido/confirmado, estorno, cancelamento e situação das notas fiscais. */
    @PostMapping("/api/public/webhooks/asaas")
    Map<String, String> webhook(@RequestHeader(value = "asaas-access-token", required = false) String token,
                                @RequestBody JsonNode event) {
        if (webhookToken.isEmpty() || token == null || !MessageDigest.isEqual(
                webhookToken.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token inválido.");
        }
        String type = event.path("event").asText();
        JsonNode payment = event.path("payment");
        JsonNode invoice = event.path("invoice");
        if (type.startsWith("PAYMENT_") && payment.hasNonNull("id")) {
            // Gravações do pagamento numa transação; a nota fiscal e o cancelamento (chamadas ao Asaas) só depois
            // do commit, para uma falha de rede não desfazer nem travar a baixa (auditoria D5).
            Runnable after = transaction.execute(tx -> payment(type, payment));
            if (after != null) after.run();
        }
        if (type.startsWith("INVOICE_") && invoice.hasNonNull("id")) {
            store.write("""
                update fiscal_notes set status=?,number=coalesce(?,number),pdf_url=coalesce(?,pdf_url),xml_url=coalesce(?,xml_url),
                    error=?,updated_at=now() where external_id=?
                """, status(text(invoice, "status")), text(invoice, "number"), text(invoice, "pdfUrl"), text(invoice, "xmlUrl"),
                text(invoice, "statusDescription"), invoice.path("id").asText());
        }
        return Map.of("status", "ok");
    }

    /** Grava o evento e devolve o que precisa rodar depois do commit (nota ou cancelamento), ou null. */
    private Runnable payment(String type, JsonNode payment) {
        String charge = payment.path("id").asText();
        List<Map<String, Object>> rows = store.rows("select id from invoices where charge_id=?", charge);
        if (rows.isEmpty()) {
            // Cobrança que o ERP não chegou a registrar (ex.: queda depois de criar no Asaas): acha a parcela pela
            // referência para o pagamento não ser ignorado (auditoria F10).
            java.util.regex.Matcher ref = java.util.regex.Pattern.compile("parcela-(\\d+)").matcher(payment.path("externalReference").asText(""));
            if (!ref.matches()) return null;
            rows = store.rows("select id from invoices where id=?", Long.parseLong(ref.group(1)));
            if (rows.isEmpty()) return null;
            store.write("update invoices set charge_id=? where id=? and charge_id is null", charge, rows.get(0).get("id"));
            store.audit(null, "Pagamento de cobrança não registrada no ERP (" + charge + ")", "Parcela", ((Number) rows.get(0).get("id")).longValue());
        }
        long invoiceId = ((Number) rows.get(0).get("id")).longValue();
        store.write("update invoices set charge_status=? where id=?", text(payment, "status"), invoiceId);
        if (type.equals("PAYMENT_RECEIVED") || type.equals("PAYMENT_CONFIRMED") || type.equals("PAYMENT_RECEIVED_IN_CASH")) {
            BigDecimal value = payment.path("value").decimalValue();
            if (value.signum() <= 0) return null;
            String date = firstNonNull(text(payment, "clientPaymentDate"), text(payment, "paymentDate"), text(payment, "confirmedDate"));
            int inserted = store.write("""
                insert into receipts(invoice_id,amount,method,paid_on,external_id) values(?,?,?,?,?) on conflict (external_id) do nothing
                """, invoiceId, value, method(text(payment, "billingType")), date == null ? Notices.today() : LocalDate.parse(date), charge);
            if (inserted == 1) {
                store.audit(null, "Pagamento confirmado pelo Asaas", "Parcela", invoiceId);
                // Nota automática só com a parcela quitada: um pagamento parcial (até de R$ 0,01) gerava nota do valor cheio (F3).
                boolean settled = store.sql("select paid >= amount from invoice_balances where id=?", invoiceId).query(Boolean.class).single();
                if (automaticNote && settled && notesConfigured()
                        && store.rows("select id from fiscal_notes where invoice_id=? and status not in ('Cancelada','Erro')", invoiceId).isEmpty()) {
                    return () -> {
                        try {
                            issueNote(invoiceId, null);
                        } catch (RuntimeException e) {
                            LOG.log(Level.WARNING, "Falha ao emitir nota automática da parcela " + invoiceId, e);
                        }
                    };
                }
            }
        } else if (type.equals("PAYMENT_REFUNDED") || type.equals("PAYMENT_CHARGEBACK_DONE")) {
            if (store.write("""
                    update receipts set reversed_at=now(),reversal_reason='Estorno informado pelo Asaas' where external_id=? and reversed_at is null
                    """, charge) == 1) {
                store.audit(null, "Estorno informado pelo Asaas", "Parcela", invoiceId);
                return () -> cancelNotes(invoiceId);
            }
        }
        return null;
    }

    /** Estorno: pede ao Asaas o cancelamento da nota da parcela; se falhar, a nota fica marcada para cancelar à mão (F5). */
    private void cancelNotes(long invoiceId) {
        for (Map<String, Object> note : store.rows("""
                select id, external_id from fiscal_notes where invoice_id=? and status not in ('Cancelada','Cancelando','Erro')
                """, invoiceId)) {
            long id = ((Number) note.get("id")).longValue();
            try {
                if (note.get("external_id") == null) throw bad("Nota sem identificação no Asaas.");
                JsonNode result = asaas("POST", "/invoices/" + note.get("external_id") + "/cancel", Map.of());
                store.write("update fiscal_notes set status=?,error=null,updated_at=now() where id=?",
                    status(firstNonNull(text(result, "status"), "PROCESSING_CANCELLATION")), id);
                store.audit(null, "Cancelamento de nota pedido após estorno", "Nota fiscal", id);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Falha ao cancelar a nota " + id + " após estorno", e);
                store.write("update fiscal_notes set error=?,updated_at=now() where id=?",
                    "Pagamento estornado: cancele esta nota no portal da prefeitura ou do Asaas.", id);
            }
        }
    }

    private static String method(String billingType) {
        return switch (billingType == null ? "" : billingType) {
            case "PIX" -> "Pix";
            case "BOLETO" -> "Boleto";
            case "CREDIT_CARD", "DEBIT_CARD" -> "Cartão";
            default -> "Transferência";
        };
    }

    private static String status(String value) {
        if (value == null) return "Solicitada";
        return switch (value) {
            case "SCHEDULED", "SYNCHRONIZED" -> "Agendada";
            case "AUTHORIZED" -> "Emitida";
            case "PROCESSING_CANCELLATION" -> "Cancelando";
            case "CANCELED", "CANCELLED" -> "Cancelada";
            case "ERROR", "CANCELLATION_DENIED" -> "Erro";
            default -> value;
        };
    }

    private static String firstNonNull(String... values) {
        for (String value : values) if (value != null) return value;
        return null;
    }

    private JsonNode asaas(String method, String path, Object body) {
        return JsonHttp.call(json, "Asaas", method, baseUrl + path, Map.of("access_token", apiKey), body);
    }

    private void requireConfigured() {
        if (!configured()) throw bad("A cobrança automática ainda não foi configurada (chave do Asaas).");
    }

    private Account finance(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "FINANCEIRO");
        return a;
    }
}
