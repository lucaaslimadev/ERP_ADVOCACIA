package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;
import java.sql.Timestamp;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class BuscaTest extends ApiTest {
    @Test
    void buscaIgnoraAcentoEMaiusculas() throws Exception {
        User owner = newUser("JURIDICO");
        long id = newCase(newClient(owner.id()), owner.id(), null);
        db.sql("update cases set title='Ação de indenização Ébano' where id=?").param(id).update();
        var cases = read(owner, "GET", "/api/work?view=cases&q=INDENIZACAO", null).get("cases");
        assertEquals(1, cases.size());
        assertEquals(id, cases.get(0).get("id").asLong());
        var found = read(owner, "GET", "/api/search?q=ebano", null).get("items");
        assertTrue(found.findValuesAsText("label").contains("Ação de indenização Ébano"));
    }

    @Test
    void movimentacoesDoDatajudViramUmAviso() throws Exception {
        User owner = newUser("JURIDICO");
        long id = newCase(newClient(owner.id()), owner.id(), null);
        for (int i = 0; i < 3; i++) {
            db.sql("insert into case_movements(case_id,code,name,complement,instance,happened_at) values(?,?,?,?,?,?)")
                .params(id, 100 + i, "Movimento " + i, "", "G1", Timestamp.from(Instant.now().minusSeconds(3600L * i))).update();
        }
        var items = read(owner, "GET", "/api/notifications", null).get("items");
        long movements = 0;
        String message = "";
        for (var item : items) if (item.get("case_id").asLong() == id && item.get("category").asText().equals("movements")) {
            movements++;
            message = item.get("message").asText();
        }
        assertEquals(1, movements);
        assertTrue(message.startsWith("3 movimentações novas do tribunal"), message);
    }

    @Test
    void visaoGeralNaoEscondeOsDeHoje() throws Exception {
        User owner = newUser("JURIDICO");
        long id = newCase(newClient(owner.id()), owner.id(), null);
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo"));
        for (int i = 1; i <= 8; i++) newTask(id, "Prazo", today.minusDays(i));
        newTask(id, "Prazo", today);
        newTask(id, "Audiência", today.plusDays(1));
        var work = read(owner, "GET", "/api/work?view=home&mine=true", null);
        long late = 0, upcoming = 0;
        for (var t : work.get("tasks")) {
            if (java.time.LocalDate.parse(t.get("due_on").asText().substring(0, 10)).isBefore(today)) late++; else upcoming++;
        }
        assertEquals(5, late);
        assertEquals(2, upcoming);
        assertEquals(8, work.get("overdueTasks").asInt());
    }
}
