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
}
