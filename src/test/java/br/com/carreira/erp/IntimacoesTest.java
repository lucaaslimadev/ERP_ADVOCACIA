package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class IntimacoesTest extends ApiTest {
    static final java.util.concurrent.atomic.AtomicLong DJEN = new java.util.concurrent.atomic.AtomicLong(System.nanoTime() % 1_000_000_000L);

    long monitor(User lawyer) {
        String oab = String.valueOf(1_000_000 + (int) (Math.random() * 8_999_999)).substring(0, 7);
        return db.sql("insert into oab_monitors(account_id,oab_number,oab_uf) values(?,?,'SP') returning id")
            .params(lawyer.id(), oab).query(Long.class).single();
    }

    long notice(long monitor, String cnj, LocalDate available, Long caseId) {
        return db.sql("""
            insert into court_notices(djen_id,monitor_id,cnj,case_id,made_available_on,published_on,term_starts_on,source)
            values(?,?,?,?,?,?,?,'Servidor') returning id""")
            .params(DJEN.incrementAndGet(), monitor, cnj, caseId, available, available.plusDays(1), available.plusDays(2))
            .query(Long.class).single();
    }

    @Test
    void pendentesNaoSomemDaLista() throws Exception {  // D1
        User lawyer = newUser("JURIDICO");
        long m = monitor(lawyer);
        Set<Long> created = new HashSet<>();
        for (int i = 0; i < 250; i++) created.add(notice(m, cnj(), LocalDate.of(2026, 1, 1).plusDays(i), null));
        JsonNode first = read(lawyer, "GET", "/api/intimacoes", null);
        assertEquals(250, first.get("pending_total").asLong());
        assertEquals(3, first.get("pages").asInt());
        assertEquals("2026-01-01", first.get("notices").get(0).get("made_available_on").asText().substring(0, 10), "mais antiga primeiro");
        Set<Long> seen = new HashSet<>();
        for (int page = 1; page <= 3; page++) {
            read(lawyer, "GET", "/api/intimacoes?pagina=" + page, null).get("notices")
                .forEach(n -> { if (n.get("status").asText().equals("Pendente")) seen.add(n.get("id").asLong()); });
        }
        assertEquals(created, seen, "todas as pendentes aparecem em alguma página");
    }

    @Test
    void intimacaoAnteriorAoProcessoEVinculadaNoCadastro() throws Exception {  // A-04
        User lawyer = newUser("JURIDICO");
        String number = cnj();
        long n = notice(monitor(lawyer), number, LocalDate.now().minusDays(3), null);
        long client = newClient(lawyer.id());
        JsonNode created = read(lawyer, "POST", "/api/cases", java.util.Map.of("clientId", client, "title", "Processo novo",
            "cnj", number, "area", "Cível", "notes", "", "shared", false));
        long caseId = created.get("id").asLong();
        var row = db.sql("select case_id, review_task_id from court_notices where id=?").param(n).query().singleRow();
        assertEquals(caseId, ((Number) row.get("case_id")).longValue());
        assertNotNull(row.get("review_task_id"), "cria a tarefa de análise");
    }

    @Test
    void intimacaoVinculadaAoCorrigirOCnj() throws Exception {  // A-04
        User lawyer = newUser("JURIDICO");
        long caseId = newCase(newClient(lawyer.id()), lawyer.id(), null);
        String number = cnj();
        long n = notice(monitor(lawyer), number, LocalDate.now().minusDays(1), null);
        read(lawyer, "PUT", "/api/cases/" + caseId, java.util.Map.of("clientId", 0, "title", "Processo", "cnj", number,
            "area", "Cível", "notes", "", "shared", false, "status", "Em andamento"));
        assertEquals(caseId, db.sql("select case_id from court_notices where id=?").param(n).query(Long.class).single());
    }

    @Test
    void inclusaoERemocaoDeFeriadoFicamNaAuditoria() throws Exception {  // B7
        User admin = admin();
        LocalDate day = LocalDate.of(2031, 3, 1 + (int) (Math.random() * 27));
        read(admin, "POST", "/api/feriados", java.util.Map.of("day", day.toString(), "description", "Suspensão de teste"));
        read(admin, "DELETE", "/api/feriados/" + day, null);
        long key = day.getYear() * 10000L + day.getMonthValue() * 100L + day.getDayOfMonth();
        assertEquals(2, db.sql("select count(*) from audit where entity='Feriado' and entity_id=?").param(key).query(Long.class).single());
    }

    @Test
    void primeiraBuscaDeOabNovaCobre30Dias() throws Exception {  // F7
        User admin = admin();
        User lawyer = newUser("JURIDICO");
        String oab = String.valueOf(1_000_000 + System.nanoTime() % 8_999_999);
        long id = read(admin, "POST", "/api/intimacoes/monitores",
            java.util.Map.of("accountId", lawyer.id(), "oabNumber", oab, "oabUf", "SP")).get("id").asLong();
        for (JsonNode m : read(admin, "GET", "/api/intimacoes", null).get("monitors")) {
            if (m.get("id").asLong() == id) {
                assertEquals(Notices.today().minusDays(30).toString(), m.get("sync_from").asText().substring(0, 10));
                return;
            }
        }
        fail("monitor não listado");
    }
}
