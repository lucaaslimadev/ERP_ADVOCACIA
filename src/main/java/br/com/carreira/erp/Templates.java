package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.math.BigDecimal;
import java.security.Principal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * Modelos de documentos (procuração, contrato, declarações) com campos {{grupo.campo}} preenchidos a partir do
 * cadastro do cliente, do processo, do contrato, do advogado e do escritório. O texto gerado é revisado na tela
 * antes de imprimir, baixar em Word ou salvar no processo.
 */
@RestController
@RequestMapping("/api")
class Templates {
    private static final Pattern FIELD = Pattern.compile("\\{\\{\\s*([a-z_]+\\.[a-z_]+)\\s*}}");
    private static final Locale BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", BR);
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final List<String> FIELDS = List.of("cliente.nome", "cliente.qualificacao", "cliente.cpf_cnpj", "cliente.endereco",
        "cliente.email", "cliente.telefone", "processo.numero", "processo.titulo", "processo.area", "processo.vara",
        "processo.parte_contraria", "processo.finalidade", "processo.referencia", "contrato.descricao", "contrato.valor",
        "contrato.parcelas", "contrato.primeiro_vencimento", "advogado.nome", "advogado.oab", "escritorio.nome",
        "escritorio.endereco", "escritorio.cidade", "data.extenso", "data.hoje");

    private final Store store;

    Templates(Store store) {
        this.store = store;
    }

    @GetMapping("/modelos")
    Map<String, Object> list(Principal principal) {
        legal(principal);
        return Map.of("templates", store.rows("select * from document_templates where active order by name"),
            "office", store.row("select * from office_settings where id=1"), "fields", FIELDS);
    }

    record TemplateInput(String name, String body) {}

    @PostMapping("/modelos")
    @Transactional
    Map<String, Long> create(Principal principal, @RequestBody TemplateInput input) {
        Account a = admin(principal);
        long id = store.insert("insert into document_templates(name,body) values(?,?)",
            required(input.name(), 120), required(input.body(), 60000));
        store.audit(a, "Modelo de documento criado", "Modelo", id);
        return Map.of("id", id);
    }

    @PutMapping("/modelos/{id}")
    @Transactional
    void update(Principal principal, @PathVariable long id, @RequestBody TemplateInput input) {
        Account a = admin(principal);
        store.row("select id from document_templates where id=?", id);
        store.write("update document_templates set name=?,body=?,updated_at=now() where id=?",
            required(input.name(), 120), required(input.body(), 60000), id);
        store.audit(a, "Modelo de documento alterado", "Modelo", id);
    }

    @DeleteMapping("/modelos/{id}")
    @Transactional
    void remove(Principal principal, @PathVariable long id) {
        Account a = admin(principal);
        store.write("update document_templates set active=false where id=?", id);
        store.audit(a, "Modelo de documento removido", "Modelo", id);
    }

    record Office(String name, String document, String address, String city, String state, String email, String phone) {}

    @PutMapping("/escritorio")
    @Transactional
    void office(Principal principal, @RequestBody Office input) {
        Account a = admin(principal);
        store.write("""
            update office_settings set name=?,document=?,address=?,city=?,state=?,email=?,phone=?,updated_at=now() where id=1
            """, required(input.name(), 160), optional(input.document(), 30), optional(input.address(), 300),
            optional(input.city(), 80), optional(input.state(), 2).toUpperCase(BR), optional(input.email(), 160), optional(input.phone(), 40));
        store.audit(a, "Dados do escritório alterados", "Escritório", 1);
    }

    record Generate(Long clientId, Long caseId, Long contractId) {}

    @PostMapping("/modelos/{id}/gerar")
    Map<String, Object> generate(Principal principal, @PathVariable long id, @RequestBody Generate input) {
        Account a = legal(principal);
        Map<String, Object> template = store.row("select * from document_templates where id=? and active", id);
        Map<String, Object> kase = null;
        Long clientId = input.clientId();
        if (input.caseId() != null) {
            kase = store.accessibleCase(a, input.caseId());
            clientId = ((Number) kase.get("client_id")).longValue();
        }
        if (clientId == null) throw bad("Selecione o cliente.");
        Map<String, Object> client = store.row("""
            select * from clients c where c.id=? and (? or c.owner_id=? or exists(select 1 from cases g where g.client_id=c.id and ?=any(array[g.owner_id,g.backup_id])))
            """, clientId, a.is("ADMIN"), a.id(), a.id());
        Map<String, Object> contract = input.contractId() == null ? null
            : store.row("""
                select c.*, (select count(*) from invoices i where i.contract_id=c.id) as installment_count,
                       (select min(due_on) from invoices i where i.contract_id=c.id) as first_due
                from contracts c where c.id=? and c.client_id=?
                """, input.contractId(), clientId);
        Map<String, String> values = values(a, client, kase, contract);
        List<String> missing = new ArrayList<>();
        Matcher m = FIELD.matcher((String) template.get("body"));
        StringBuilder text = new StringBuilder();
        while (m.find()) {
            String key = m.group(1);
            String value = values.get(key);
            if ((value == null || value.isBlank()) && !key.equals("processo.referencia")) {
                if (!missing.contains(key)) missing.add(key);
                value = "[PREENCHER: " + key + "]";
            }
            if (value == null) value = "";
            m.appendReplacement(text, Matcher.quoteReplacement(value));
        }
        m.appendTail(text);
        store.audit(a, "Documento gerado a partir de modelo", "Modelo", id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("title", template.get("name") + " - " + client.get("name"));
        result.put("text", text.toString());
        result.put("missing", missing);
        result.put("caseId", kase == null ? null : kase.get("id"));
        return result;
    }

    private Map<String, String> values(Account a, Map<String, Object> c, Map<String, Object> kase, Map<String, Object> contract) {
        Map<String, Object> office = store.row("select * from office_settings where id=1");
        Map<String, String> v = new LinkedHashMap<>();
        boolean pj = "PJ".equals(c.get("person_type"));
        String document = s(c.get("document"));
        String formattedDocument = document.isEmpty() ? "" : (pj ? "CNPJ " : "CPF ") + formatDocument(document);
        String address = address(c);
        v.put("cliente.nome", s(c.get("name")).toUpperCase(BR));
        v.put("cliente.cpf_cnpj", formattedDocument);
        v.put("cliente.endereco", address);
        v.put("cliente.email", s(c.get("email")));
        v.put("cliente.telefone", s(c.get("phone")));
        v.put("cliente.qualificacao", qualification(c, pj, document, address));
        if (kase != null) {
            String cnj = s(kase.get("cnj"));
            v.put("processo.numero", cnj);
            v.put("processo.titulo", s(kase.get("title")));
            v.put("processo.area", s(kase.get("area")));
            v.put("processo.vara", s(kase.get("court_organ")));
            v.put("processo.parte_contraria", String.join(", ", store.sql("""
                select name from case_parties where case_id=? and kind='Parte contrária' order by name
                """, kase.get("id")).query(String.class).list()));
            v.put("processo.finalidade", cnj.isEmpty() ? "atuar no caso \"" + kase.get("title") + "\""
                : "atuar no processo nº " + cnj + (s(kase.get("court_organ")).isEmpty() ? "" : ", em trâmite perante " + kase.get("court_organ")));
            v.put("processo.referencia", cnj.isEmpty() ? "" : ", inclusive no processo nº " + cnj);
        } else {
            v.put("processo.finalidade", "a defesa de seus direitos e interesses");
            v.put("processo.referencia", "");
        }
        if (contract != null) {
            v.put("contrato.descricao", s(contract.get("description")));
            v.put("contrato.valor", money((BigDecimal) contract.get("total")));
            v.put("contrato.parcelas", ((Number) contract.get("installment_count")).intValue() == 0 ? "" : String.valueOf(contract.get("installment_count")));
            v.put("contrato.primeiro_vencimento", contract.get("first_due") == null ? ""
                : SHORT_DATE.format(((java.sql.Date) contract.get("first_due")).toLocalDate()));
        }
        v.put("advogado.nome", a.name());
        v.put("advogado.oab", String.join(" e ", store.sql("""
            select 'OAB/' || oab_uf || ' nº ' || oab_number from oab_monitors where account_id=? order by id
            """, a.id()).query(String.class).list()));
        v.put("escritorio.nome", s(office.get("name")));
        String city = s(office.get("city")) + (s(office.get("state")).isEmpty() ? "" : "/" + office.get("state"));
        v.put("escritorio.endereco", String.join(", ", java.util.stream.Stream.of(s(office.get("address")), city)
            .filter(x -> !x.isBlank()).toList()));
        v.put("escritorio.cidade", s(office.get("city")));
        LocalDate today = Notices.today();
        v.put("data.extenso", LONG_DATE.format(today));
        v.put("data.hoje", SHORT_DATE.format(today));
        return v;
    }

    private static String qualification(Map<String, Object> c, boolean pj, String document, String address) {
        List<String> parts = new ArrayList<>();
        parts.add(s(c.get("name")).toUpperCase(BR));
        if (pj) {
            parts.add("pessoa jurídica de direito privado");
            if (!document.isEmpty()) parts.add("inscrita no CNPJ sob o nº " + formatDocument(document));
            if (!address.isEmpty()) parts.add("com sede em " + address);
            if (!s(c.get("email")).isEmpty()) parts.add("endereço eletrônico " + c.get("email"));
            if (!s(c.get("representative")).isEmpty()) parts.add("neste ato representada por " + c.get("representative"));
        } else {
            for (String key : List.of("nationality", "marital_status", "profession")) if (!s(c.get(key)).isEmpty()) parts.add(s(c.get(key)));
            if (!s(c.get("rg")).isEmpty()) parts.add("portador(a) do RG nº " + c.get("rg"));
            if (!document.isEmpty()) parts.add("inscrito(a) no CPF sob o nº " + formatDocument(document));
            if (!s(c.get("email")).isEmpty()) parts.add("endereço eletrônico " + c.get("email"));
            if (!address.isEmpty()) parts.add("residente e domiciliado(a) em " + address);
        }
        return String.join(", ", parts);
    }

    static String address(Map<String, Object> c) {
        List<String> parts = new ArrayList<>();
        String street = s(c.get("address_street"));
        if (!street.isEmpty()) parts.add(street + (s(c.get("address_number")).isEmpty() ? "" : ", nº " + c.get("address_number")));
        if (!s(c.get("address_complement")).isEmpty()) parts.add(s(c.get("address_complement")));
        if (!s(c.get("address_district")).isEmpty()) parts.add("bairro " + c.get("address_district"));
        String city = s(c.get("address_city")) + (s(c.get("address_state")).isEmpty() ? "" : "/" + c.get("address_state"));
        if (!city.isBlank()) parts.add(city);
        String zip = s(c.get("address_zip"));
        if (zip.length() == 8) parts.add("CEP " + zip.substring(0, 5) + "-" + zip.substring(5));
        return String.join(", ", parts);
    }

    static String formatDocument(String d) {
        return d.length() == 11 ? d.replaceFirst("(\\d{3})(\\d{3})(\\d{3})(\\d{2})", "$1.$2.$3-$4")
            : d.replaceFirst("(\\d{2})(\\d{3})(\\d{3})(\\d{4})(\\d{2})", "$1.$2.$3/$4-$5");
    }

    private static String money(BigDecimal value) {
        return value == null ? "" : NumberFormat.getCurrencyInstance(BR).format(value);
    }

    private static String s(Object value) {
        return value == null ? "" : String.valueOf(value).strip();
    }

    private Account legal(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        return a;
    }

    private Account admin(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN");
        return a;
    }
}
