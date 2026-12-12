package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TarefasTest extends ApiTest {
    @Test
    void prazoConcluidoPorEnganoPodeSerReaberto() throws Exception {  // A-01
        User legal = newUser("JURIDICO");
        long task = newTask(newCase(newClient(legal.id()), legal.id(), null), "Prazo", LocalDate.now().plusDays(2));
        read(legal, "PUT", "/api/tasks/" + task + "/complete", null);
        assertEquals(legal.id(), db.sql("select completed_by from tasks where id=?").param(task).query(Long.class).single());
        read(legal, "PUT", "/api/tasks/" + task + "/reopen", null);
        assertTrue(db.sql("select completed_at is null and completed_by is null from tasks where id=?").param(task).query(Boolean.class).single());
        assertEquals(1, db.sql("select count(*) from audit where action='Compromisso reaberto' and entity_id=?").param(task).query(Long.class).single());
    }

    @Test
    void outroAdvogadoNaoReabre() throws Exception {
        User owner = newUser("JURIDICO");
        long task = newTask(newCase(newClient(owner.id()), owner.id(), null), "Prazo", LocalDate.now());
        read(owner, "PUT", "/api/tasks/" + task + "/complete", null);
        assertEquals(404, status(newUser("JURIDICO"), "PUT", "/api/tasks/" + task + "/reopen", null));
        assertEquals(403, status(newUser("FINANCEIRO"), "PUT", "/api/tasks/" + task + "/reopen", null));
    }

    @Test
    void cnjComDigitoErradoERecusado() throws Exception {  // A-05
        User legal = newUser("JURIDICO");
        long client = newClient(legal.id());
        String good = cnj();
        String wrong = good.substring(0, 8) + (char) ('0' + (good.charAt(8) - '0' + 1) % 10) + good.substring(9);
        var body = new java.util.HashMap<String, Object>(java.util.Map.of("clientId", client, "title", "P", "area", "Cível",
            "notes", "", "shared", false));
        body.put("cnj", wrong);
        assertEquals(400, status(legal, "POST", "/api/cases", body));
        body.put("cnj", good);
        assertEquals(200, status(legal, "POST", "/api/cases", body));
    }

    @Test
    void datasAbsurdasSaoRecusadas() throws Exception {  // A-09
        User legal = newUser("JURIDICO");
        long caseId = newCase(newClient(legal.id()), legal.id(), null);
        var task = new java.util.HashMap<String, Object>(java.util.Map.of("caseId", caseId, "title", "Prazo", "kind", "Prazo", "dueOn", "1999-01-01"));
        assertEquals(400, status(legal, "POST", "/api/tasks", task));
        task.put("dueOn", LocalDate.now().plusDays(10).toString());
        assertEquals(200, status(legal, "POST", "/api/tasks", task));
        assertEquals(400, status(admin(), "POST", "/api/expenses", java.util.Map.of("description", "Custas", "category", "Operacional",
            "amount", 10, "dueOn", "2099-01-01")));
    }

    @Test
    void duploEnvioNaoDuplicaProcessoSemCnj() throws Exception {  // A-10
        User legal = newUser("JURIDICO");
        long client = newClient(legal.id());
        var body = java.util.Map.<String, Object>of("clientId", client, "title", "Ação de cobrança", "cnj", "", "area", "Cível",
            "notes", "", "shared", false);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var a = pool.submit(() -> read(legal, "POST", "/api/cases", body).get("id").asLong());
        var b = pool.submit(() -> read(legal, "POST", "/api/cases", body).get("id").asLong());
        assertEquals(a.get(), b.get());
        assertEquals(1, db.sql("select count(*) from cases where client_id=?").param(client).query(Long.class).single());
    }
}
