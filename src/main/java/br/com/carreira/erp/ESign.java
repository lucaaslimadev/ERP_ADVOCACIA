package br.com.carreira.erp;

import static br.com.carreira.erp.JsonHttp.text;
import static br.com.carreira.erp.Store.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Assinatura eletrônica pela ZapSign: o ERP gera o PDF do contrato ou do documento, envia aos signatários
 * (por e-mail e link) e, quando todos assinam, guarda o PDF assinado e avança o contrato para "Assinado".
 */
@RestController
class ESign {
    private static final Logger LOG = Logger.getLogger(ESign.class.getName());
    private final Store store;
    private final ObjectMapper json;
    private final String token;
    private final String baseUrl;
    private final String webhookToken;
    private final org.springframework.transaction.support.TransactionTemplate transaction;

    ESign(Store store, ObjectMapper json, org.springframework.transaction.PlatformTransactionManager manager,
          @Value("${ZAPSIGN_API_TOKEN:}") String token,
          @Value("${ZAPSIGN_URL:https://sandbox.api.zapsign.com.br/api/v1}") String baseUrl,
          @Value("${ZAPSIGN_WEBHOOK_TOKEN:}") String webhookToken) {
        this.store = store;
        this.json = json;
        this.token = token.strip();
        this.baseUrl = baseUrl.replaceFirst("/+$", "");
        this.webhookToken = webhookToken.strip();
        this.transaction = new org.springframework.transaction.support.TransactionTemplate(manager);
    }

    /** Maior PDF assinado aceito da ZapSign. */
    static final int MAX_SIGNED_PDF = 25 * 1024 * 1024;

    boolean configured() {
        return !token.isEmpty();
    }

    Map<String, Object> status() {
        return Map.of("configured", configured(), "sandbox", baseUrl.contains("sandbox") || baseUrl.contains("localhost"));
    }

    record Request(String title, String text, Long contractId, Long caseId, boolean includeMe) {}

    @PostMapping("/api/assinaturas")
    Map<String, Object> send(Principal principal, @RequestBody Request input) {
        Account a = store.account(principal.getName());
        if (!configured()) throw bad("A assinatura eletrônica ainda não foi configurada (chave da ZapSign).");
        String title = required(input.title(), 180);
        String text = required(input.text(), 200_000);
        if (text.contains("[PREENCHER:")) throw bad("Complete os campos marcados com [PREENCHER] antes de enviar para assinatura.");
        Long contractId = input.contractId();
        Long documentId = null;
        long clientId;
        if (contractId != null) {
            a.require("ADMIN", "FINANCEIRO");
            Map<String, Object> contract = store.row("select client_id,status from contracts where id=?", contractId);
            if (!List.of("Rascunho", "Aguardando assinatura").contains(contract.get("status"))) {
                throw bad("Só é possível enviar contratos em rascunho ou aguardando assinatura.");
            }
            if (!store.rows("select id from esign_requests where contract_id=? and status='Enviado'", contractId).isEmpty()) {
                throw bad("Este contrato já foi enviado para assinatura. Cancele o envio anterior na ZapSign ou aguarde.");
            }
            clientId = ((Number) contract.get("client_id")).longValue();
        } else {
            a.require("ADMIN", "JURIDICO");
            if (input.caseId() == null) throw bad("Selecione o processo para guardar o documento.");
            clientId = ((Number) store.accessibleCase(a, input.caseId()).get("client_id")).longValue();
        }
        Map<String, Object> client = store.row("select name,email,phone from clients where id=?", clientId);
        byte[] pdf = Pdfs.fromText(title, text);
        if (contractId == null) {
            String name = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").strip();
            documentId = store.insert("insert into documents(case_id,name,mime_type,shared) values(?,?,?,false)",
                input.caseId(), Mail.limit(name, 170) + ".pdf", MediaType.APPLICATION_PDF_VALUE);
            store.write("insert into document_versions(document_id,version,payload) values(?,1,?)", documentId, pdf);
        }
        List<Map<String, Object>> signers = new ArrayList<>();
        signers.add(signer((String) client.get("name"), (String) client.get("email"), (String) client.get("phone")));
        if (input.includeMe()) signers.add(signer(a.name(), a.email(), null));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", title);
        body.put("base64_pdf", Base64.getEncoder().encodeToString(pdf));
        body.put("lang", "pt-br");
        body.put("disable_signer_emails", false);
        body.put("signers", signers);
        long id = store.insert("""
            insert into esign_requests(title,contract_id,document_id,client_id,created_by) values(?,?,?,?,?)
            """, title, contractId, documentId, clientId, a.id());
        body.put("external_id", "assinatura-" + id);
        JsonNode doc;
        try {
            doc = JsonHttp.call(json, "ZapSign", "POST", baseUrl + "/docs/", headers(), body);
        } catch (RuntimeException e) {
            store.write("delete from esign_requests where id=?", id);
            if (documentId != null) {
                store.write("delete from document_versions where document_id=?", documentId);
                store.write("delete from documents where id=?", documentId);
            }
            throw e;
        }
        store.write("update esign_requests set external_id=?,signers=?::jsonb where id=?", text(doc, "token"), signersJson(doc), id);
        if (contractId != null) {
            store.write("update contracts set status='Aguardando assinatura' where id=? and status='Rascunho'", contractId);
        }
        store.audit(a, "Enviado para assinatura eletrônica", contractId != null ? "Contrato" : "Documento",
            contractId != null ? contractId : documentId);
        return request(id);
    }

    @GetMapping("/api/assinaturas")
    List<Map<String, Object>> list(Principal principal, @RequestParam(required = false) Long contractId,
                                   @RequestParam(required = false) Long caseId) {
        Account a = store.account(principal.getName());
        if (contractId != null) {
            a.require("ADMIN", "FINANCEIRO");
            return store.rows("select id,external_id,title,contract_id,document_id,client_id,status,signers::text as signers,signed_at,last_error,created_at from esign_requests where contract_id=? order by id desc", contractId);
        }
        a.require("ADMIN", "JURIDICO");
        if (caseId == null) throw bad("Informe o processo.");
        store.accessibleCase(a, caseId);
        return store.rows("""
            select r.id,r.external_id,r.title,r.contract_id,r.document_id,r.client_id,r.status,r.signers::text as signers,
                   r.signed_at,r.last_error,r.created_at
            from esign_requests r join documents d on d.id=r.document_id where d.case_id=? order by r.id desc
            """, caseId);
    }

    /** Consulta a situação na ZapSign (para quando o aviso automático não chegou). */
    @PostMapping("/api/assinaturas/{id}/atualizar")
    Map<String, Object> refresh(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO", "FINANCEIRO");
        // Contrato: ADMIN e FINANCEIRO. Documento de processo: ADMIN ou o responsável pelo processo (auditoria B5).
        Map<String, Object> request = store.row("""
            select r.external_id from esign_requests r left join documents d on d.id=r.document_id left join cases c on c.id=d.case_id
            where r.id=? and (? or (r.contract_id is not null and ?) or (r.document_id is not null and ?=any(array[c.owner_id,c.backup_id])))
            """, id, a.is("ADMIN"), a.is("FINANCEIRO"), a.id());
        if (!configured() || request.get("external_id") == null) throw bad("Envio sem identificação na ZapSign.");
        apply(JsonHttp.call(json, "ZapSign", "GET", baseUrl + "/docs/" + request.get("external_id") + "/", headers(), null));
        return request(id);
    }

    @GetMapping("/api/contracts/{id}/contrato-assinado")
    ResponseEntity<byte[]> signedContract(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "FINANCEIRO");
        Map<String, Object> row = store.row("select description,signed_pdf from contracts where id=? and signed_pdf is not null", id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename("Contrato assinado - " + row.get("description") + ".pdf", StandardCharsets.UTF_8).build().toString())
            .body((byte[]) row.get("signed_pdf"));
    }

    @PostMapping("/api/public/webhooks/zapsign")
    Map<String, String> webhook(@RequestHeader(value = "X-Webhook-Token", required = false) String header,
                                @RequestBody JsonNode event) {
        if (webhookToken.isEmpty() || header == null || !MessageDigest.isEqual(
                webhookToken.getBytes(StandardCharsets.UTF_8), header.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token inválido.");
        }
        // O aviso só diz QUAL documento mudou. A situação e o PDF assinado vêm da própria API da ZapSign, nunca
        // do corpo do aviso: assim um aviso forjado não marca contrato como assinado nem faz o ERP baixar uma URL
        // qualquer (auditoria F6).
        String external = text(event, "token");
        if (external == null || !configured() || store.rows("select id from esign_requests where external_id=?", external).isEmpty()) {
            return Map.of("status", "ignored");
        }
        apply(JsonHttp.call(json, "ZapSign", "GET", baseUrl + "/docs/" + external + "/", headers(), null));
        return Map.of("status", "ok");
    }

    void apply(JsonNode doc) {
        String external = text(doc, "token");
        if (external == null) return;
        List<Map<String, Object>> rows = store.rows("select * from esign_requests where external_id=?", external);
        if (rows.isEmpty()) return;
        Map<String, Object> request = rows.get(0);
        long id = ((Number) request.get("id")).longValue();
        if (doc.path("signers").isArray() && !doc.path("signers").isEmpty()) {
            store.write("update esign_requests set signers=?::jsonb where id=?", signersJson(doc), id);
        }
        String status = text(doc, "status");
        String event = text(doc, "event_type");
        if (request.get("signed_at") != null) return;
        if ("refused".equals(status) || "doc_refused".equals(event)) {
            store.write("update esign_requests set status='Recusado' where id=?", id);
            store.audit(null, "Assinatura eletrônica recusada", "Assinatura", id);
            return;
        }
        if (!"signed".equals(status) && !"doc_signed".equals(event)) return;
        String file = text(doc, "signed_file");
        if (file == null) return;
        byte[] signed;
        try {
            signed = JsonHttp.download(file, MAX_SIGNED_PDF);
            if (!Pdfs.isPdf(signed)) throw new IllegalStateException("O arquivo assinado não é um PDF.");
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Falha ao baixar o PDF assinado " + external, e);
            store.write("update esign_requests set last_error='Falha ao baixar o PDF assinado' where id=?", id);
            return;
        }
        // PDF já baixado (fora da transação). As gravações vão juntas: se uma falhar, nada fica marcado como
        // assinado e o próximo aviso ou "Atualizar" refaz tudo (auditoria D5).
        final byte[] pdf = signed;
        transaction.executeWithoutResult(tx -> saveSigned(request, id, external, pdf));
    }

    private void saveSigned(Map<String, Object> request, long id, String external, byte[] signed) {
        if (store.write("update esign_requests set status='Assinado',signed_at=now(),last_error=null where id=? and signed_at is null", id) != 1) return;
        Long contract = request.get("contract_id") == null ? null : ((Number) request.get("contract_id")).longValue();
        Long document = request.get("document_id") == null ? null : ((Number) request.get("document_id")).longValue();
        if (contract != null) {
            store.write("""
                update contracts set signed_pdf=?, status=case when status in ('Rascunho','Aguardando assinatura') then 'Assinado' else status end,
                    signed_on=coalesce(signed_on, ?), signature_reference=coalesce(signature_reference, ?) where id=?
                """, signed, Notices.today(), "Assinatura eletrônica ZapSign " + external, contract);
            Map<String, Object> c = store.row("select case_id,description from contracts where id=?", contract);
            if (c.get("case_id") != null) {
                long doc2 = store.insert("insert into documents(case_id,name,mime_type,shared) values(?,?,?,false)",
                    c.get("case_id"), Mail.limit("Contrato assinado - " + c.get("description"), 170) + ".pdf", MediaType.APPLICATION_PDF_VALUE);
                store.write("insert into document_versions(document_id,version,payload) values(?,1,?)", doc2, signed);
            }
            store.audit(null, "Contrato assinado eletronicamente", "Contrato", contract);
        }
        if (document != null) {
            store.write("""
                insert into document_versions(document_id,version,payload)
                select ?,coalesce(max(version),0)+1,? from document_versions where document_id=?
                """, document, signed, document);
            store.audit(null, "Documento assinado eletronicamente", "Documento", document);
        }
    }

    private Map<String, Object> signer(String name, String email, String phone) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("name", name);
        boolean hasEmail = email != null && !email.isBlank();
        if (hasEmail) s.put("email", email);
        s.put("send_automatic_email", hasEmail);
        s.put("auth_mode", "assinaturaTela");
        String digits = JsonHttp.digits(phone);
        if (digits.startsWith("55") && digits.length() > 11) digits = digits.substring(2);
        if (digits.length() >= 10) {
            s.put("phone_country", "55");
            s.put("phone_number", digits);
        }
        return s;
    }

    private String signersJson(JsonNode doc) {
        ArrayNode list = json.createArrayNode();
        doc.path("signers").forEach(s -> list.addObject().put("name", s.path("name").asText())
            .put("email", s.path("email").asText()).put("status", s.path("status").asText())
            .put("sign_url", s.path("sign_url").asText()).put("signed_at", s.path("signed_at").asText(null)));
        return list.toString();
    }

    private Map<String, Object> request(long id) {
        return store.row("select id,external_id,title,contract_id,document_id,client_id,status,signers::text as signers,signed_at,last_error,created_at from esign_requests where id=?", id);
    }

    private Map<String, String> headers() {
        return Map.of("Authorization", "Bearer " + token);
    }
}
