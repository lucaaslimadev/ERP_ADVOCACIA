package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.security.Principal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Cadastro completo de clientes, partes dos processos e pesquisa de conflito de interesses. */
@RestController
@RequestMapping("/api")
class People {
    static final List<String> PARTY_KINDS = List.of("Parte contrária", "Terceiro interessado", "Litisconsorte", "Testemunha", "Outro");
    private final Store store;

    People(Store store) {
        this.store = store;
    }

    record ClientInput(String personType, String name, String email, String phone, String document, String rg,
                       LocalDate birthDate, String nationality, String maritalStatus, String profession, String representative,
                       String addressZip, String addressStreet, String addressNumber, String addressComplement,
                       String addressDistrict, String addressCity, String addressState, String notes) {}

    @PostMapping("/clients")
    @Transactional
    Map<String, Long> create(Principal principal, @RequestBody ClientInput input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "FINANCEIRO", "JURIDICO");
        Map<String, Object> values = values(input, null);
        long id = store.insert("""
            insert into clients(name,email,phone,person_type,document,rg,birth_date,nationality,marital_status,profession,
                representative,address_zip,address_street,address_number,address_complement,address_district,address_city,
                address_state,notes,owner_id) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """, append(values.values(), a.is("JURIDICO") ? a.id() : null));
        store.audit(a, "Cliente cadastrado", "Cliente", id);
        return Map.of("id", id);
    }

    @PutMapping("/clients/{id}")
    @Transactional
    void update(Principal principal, @PathVariable long id, @RequestBody ClientInput input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "FINANCEIRO", "JURIDICO");
        store.row("""
            select id from clients c where c.id=? and (? or c.owner_id=?
                or exists(select 1 from cases ca where ca.client_id=c.id and ?=any(array[ca.owner_id,ca.backup_id]))) for update
            """, id, a.is("ADMIN", "FINANCEIRO"), a.id(), a.id());
        Map<String, Object> values = values(input, id);
        store.write("""
            update clients set name=?,email=?,phone=?,person_type=?,document=?,rg=?,birth_date=?,nationality=?,marital_status=?,
                profession=?,representative=?,address_zip=?,address_street=?,address_number=?,address_complement=?,
                address_district=?,address_city=?,address_state=?,notes=? where id=?
            """, append(values.values(), id));
        store.audit(a, "Cadastro do cliente atualizado", "Cliente", id);
    }

    private Map<String, Object> values(ClientInput in, Long currentId) {
        String type = choice(in.personType() == null ? "PF" : in.personType(), "PF", "PJ");
        String email = optional(in.email(), 254).toLowerCase(java.util.Locale.ROOT);
        if (!email.isEmpty()) {
            email = email(email);
            store.lockClientEmail(email);
            if (!store.rows("select id from clients where lower(email)=? and id<>coalesce(?,-1) limit 1", email, currentId).isEmpty()) {
                throw bad("Já existe um cliente com este e-mail.");
            }
        }
        String document = document(in.document(), type);
        if (!document.isEmpty() && !store.rows("select id from clients where document=? and id<>coalesce(?,-1)", document, currentId).isEmpty()) {
            throw bad("Já existe um cliente com este " + (type.equals("PF") ? "CPF." : "CNPJ."));
        }
        String uf = optional(in.addressState(), 2).toUpperCase(java.util.Locale.ROOT);
        if (!uf.isEmpty() && !uf.matches("[A-Z]{2}")) throw bad("Informe a UF com duas letras.");
        String zip = optional(in.addressZip(), 10).replaceAll("\\D", "");
        if (!zip.isEmpty() && zip.length() != 8) throw bad("Informe o CEP com 8 dígitos.");
        if (in.birthDate() != null && (in.birthDate().isAfter(LocalDate.now()) || in.birthDate().getYear() < 1900)) {
            throw bad("Confira a data de nascimento.");
        }
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("name", required(in.name(), 160));
        v.put("email", email);
        v.put("phone", optional(in.phone(), 40));
        v.put("person_type", type);
        v.put("document", document);
        v.put("rg", type.equals("PF") ? optional(in.rg(), 30) : "");
        v.put("birth_date", type.equals("PF") ? in.birthDate() : null);
        v.put("nationality", optional(in.nationality(), 60));
        v.put("marital_status", type.equals("PF") ? optional(in.maritalStatus(), 40) : "");
        v.put("profession", type.equals("PF") ? optional(in.profession(), 80) : "");
        v.put("representative", type.equals("PJ") ? optional(in.representative(), 200) : "");
        v.put("address_zip", zip);
        v.put("address_street", optional(in.addressStreet(), 160));
        v.put("address_number", optional(in.addressNumber(), 20));
        v.put("address_complement", optional(in.addressComplement(), 80));
        v.put("address_district", optional(in.addressDistrict(), 80));
        v.put("address_city", optional(in.addressCity(), 80));
        v.put("address_state", uf);
        v.put("notes", optional(in.notes(), 4000));
        return v;
    }

    private static Object[] append(java.util.Collection<Object> values, Object last) {
        List<Object> all = new ArrayList<>(values);
        all.add(last);
        return all.toArray();
    }

    // ---------- partes ----------

    record PartyInput(String name, String document, String kind, String lawyer) {}

    @PostMapping("/cases/{id}/parties")
    @Transactional
    Map<String, Object> addParty(Principal principal, @PathVariable long id, @RequestBody PartyInput input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        store.accessibleCase(a, id);
        String name = required(input.name(), 200);
        String document = document(input.document(), null);
        String kind = choice(input.kind(), PARTY_KINDS.toArray(String[]::new));
        long party = store.insert("insert into case_parties(case_id,name,document,kind,lawyer) values(?,?,?,?,?)",
            id, name, document, kind, optional(input.lawyer(), 200));
        store.audit(a, "Parte cadastrada no processo", "Processo", id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", party);
        result.put("conflicts", "Parte contrária".equals(kind) ? clientMatches(a, name, document) : List.of());
        return result;
    }

    @DeleteMapping("/parties/{id}")
    @Transactional
    void removeParty(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        long caseId = ((Number) store.row("select case_id from case_parties where id=?", id).get("case_id")).longValue();
        store.accessibleCase(a, caseId);
        store.write("delete from case_parties where id=?", id);
        store.audit(a, "Parte removida do processo", "Processo", caseId);
    }

    // ---------- conflito de interesses ----------

    /**
     * Procura o nome (ou CPF/CNPJ) entre clientes, partes de processos e interessados. Ajuda a revisão humana:
     * o resultado aponta onde a pessoa já aparece, para o advogado avaliar se há conflito.
     */
    @GetMapping("/conflitos")
    Map<String, Object> conflicts(Principal principal, @RequestParam String termo) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        String term = required(termo, 160);
        String digits = term.replaceAll("\\D", "");
        boolean byDocument = digits.length() == 11 || digits.length() == 14;
        String name = term.strip();
        if (!byDocument && name.length() < 3) throw bad("Digite pelo menos 3 letras do nome ou o CPF/CNPJ completo.");
        String like = "%" + name + "%";
        List<Map<String, Object>> found = new ArrayList<>();
        found.addAll(store.rows("""
            select 'Cliente do escritório' as relation, c.id as client_id, null::bigint as case_id, c.name, c.document,
                   '' as case_title, '' as detail,
                   (c.owner_id=? or exists(select 1 from cases g where g.client_id=c.id and ?=any(array[g.owner_id,g.backup_id]))) as mine
            from clients c where (? and c.document=?) or (not ? and plain_name(c.name) like plain_name(?))
            order by c.name limit 50
            """, a.id(), a.id(), byDocument, digits, byDocument, like));
        found.addAll(store.rows("""
            select p.kind as relation, cl.id as client_id, ca.id as case_id, p.name, p.document, ca.title as case_title,
                   'Cliente do processo: ' || cl.name as detail, ?=any(array[ca.owner_id,ca.backup_id]) as mine
            from case_parties p join cases ca on ca.id=p.case_id join clients cl on cl.id=ca.client_id
            where (? and p.document=?) or (not ? and plain_name(p.name) like plain_name(?))
            order by p.name limit 50
            """, a.id(), byDocument, digits, byDocument, like));
        if (!byDocument) {
            found.addAll(store.rows("""
                select 'Interessado (contato do site/CRM)' as relation, l.client_id, null::bigint as case_id, l.name, '' as document,
                       '' as case_title, l.status as detail, coalesce(l.owner_id=?, false) as mine
                from leads l where plain_name(l.name) like plain_name(?) and l.client_id is null order by l.name limit 30
                """, a.id(), like));
        }
        // Conflito é do escritório inteiro, então a ocorrência aparece; mas, na carteira de outro advogado, sem
        // revelar cliente, processo nem documento (auditoria B3). O ADMIN vê tudo.
        boolean admin = a.is("ADMIN");
        found.replaceAll(row -> {
            Map<String, Object> r = new LinkedHashMap<>(row);
            boolean mine = Boolean.TRUE.equals(r.remove("mine"));
            if (admin || mine) return r;
            r.put("client_id", null);
            r.put("case_id", null);
            r.put("case_title", "");
            r.put("document", "");
            r.put("detail", "Na carteira de outro advogado: consulte a administração.");
            return r;
        });
        boolean opposing = found.stream().anyMatch(r -> "Parte contrária".equals(r.get("relation")));
        boolean client = found.stream().anyMatch(r -> "Cliente do escritório".equals(r.get("relation")));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("matches", found);
        result.put("alert", opposing && client ? "Atenção: a pessoa é cliente do escritório e também parte contrária em processo."
            : opposing ? "Atenção: a pessoa aparece como parte contrária em processo do escritório."
            : found.isEmpty() ? "Nenhuma ocorrência encontrada." : "");
        return result;
    }

    private List<Map<String, Object>> clientMatches(Account a, String name, String document) {
        // Cliente de outro advogado: avisa do possível conflito sem devolver id nem documento (B3).
        return store.rows("""
            select case when mine then id end as id, name, case when mine then document else '' end as document, mine
            from (select c.*, (? or c.owner_id=? or exists(select 1 from cases g where g.client_id=c.id and ?=any(array[g.owner_id,g.backup_id]))) as mine
                  from clients c) c
            where (?<>'' and document=?) or plain_name(name)=plain_name(?) order by name limit 10
            """, a.is("ADMIN"), a.id(), a.id(), document, document, name);
    }

    // ---------- CPF/CNPJ ----------

    static String document(String value, String type) {
        String digits = optional(value, 20).replaceAll("\\D", "");
        if (digits.isEmpty()) return "";
        if ("PF".equals(type) && digits.length() != 11) throw bad("Informe o CPF com 11 dígitos.");
        if ("PJ".equals(type) && digits.length() != 14) throw bad("Informe o CNPJ com 14 dígitos.");
        if (digits.length() == 11 && !validCpf(digits)) throw bad("CPF inválido. Confira os números.");
        if (digits.length() == 14 && !validCnpj(digits)) throw bad("CNPJ inválido. Confira os números.");
        if (digits.length() != 11 && digits.length() != 14) throw bad("Informe um CPF (11 dígitos) ou CNPJ (14 dígitos).");
        return digits;
    }

    static boolean validCpf(String d) {
        if (d.chars().distinct().count() == 1) return false;
        for (int position = 9; position <= 10; position++) {
            int sum = 0;
            for (int i = 0; i < position; i++) sum += (d.charAt(i) - '0') * (position + 1 - i);
            int check = (sum * 10) % 11 % 10;
            if (check != d.charAt(position) - '0') return false;
        }
        return true;
    }

    static boolean validCnpj(String d) {
        if (d.chars().distinct().count() == 1) return false;
        int[] weights = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        for (int position = 12; position <= 13; position++) {
            int sum = 0;
            for (int i = 0; i < position; i++) sum += (d.charAt(i) - '0') * weights[i + 13 - position];
            int check = sum % 11 < 2 ? 0 : 11 - sum % 11;
            if (check != d.charAt(position) - '0') return false;
        }
        return true;
    }
}
