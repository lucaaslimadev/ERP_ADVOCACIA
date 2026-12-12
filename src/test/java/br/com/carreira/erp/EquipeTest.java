package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EquipeTest extends ApiTest {
    @Test
    void adminTrocaOResponsavelEONovoDonoVeOsPrazos() throws Exception {  // A-02
        User old = newUser("JURIDICO"), heir = newUser("JURIDICO");
        long caseId = newCase(newClient(old.id()), old.id(), null);
        newTask(caseId, "Prazo", LocalDate.now().plusDays(3));
        assertEquals(404, status(heir, "GET", "/api/cases/" + caseId, null));
        assertEquals(403, status(old, "PUT", "/api/cases/" + caseId + "/responsavel", Map.of("ownerId", heir.id())));
        read(admin(), "PUT", "/api/cases/" + caseId + "/responsavel", Map.of("ownerId", heir.id()));
        assertEquals(1, read(heir, "GET", "/api/cases/" + caseId, null).get("tasks").size());
    }

    @Test
    void edicaoDoProcessoPeloAdminRespeitaOResponsavel() throws Exception {
        User old = newUser("JURIDICO"), heir = newUser("JURIDICO");
        long caseId = newCase(newClient(old.id()), old.id(), null);
        var body = new HashMap<String, Object>(Map.of("clientId", 0, "title", "Processo", "cnj", "", "area", "Cível",
            "notes", "", "shared", false, "status", "Em andamento", "ownerId", heir.id()));
        read(admin(), "PUT", "/api/cases/" + caseId, body);
        assertEquals(heir.id(), db.sql("select owner_id from cases where id=?").param(caseId).query(Long.class).single());
    }

    @Test
    void suspenderQuemTemPrazosExigeTransferir() throws Exception {
        User old = newUser("JURIDICO"), heir = newUser("JURIDICO");
        long caseId = newCase(newClient(old.id()), old.id(), null);
        newTask(caseId, "Prazo", LocalDate.now().plusDays(1));
        assertEquals(400, status(admin(), "PUT", "/api/team/" + old.id() + "/enabled", Map.of("enabled", false)));
        assertTrue(db.sql("select enabled from accounts where id=?").param(old.id()).query(Boolean.class).single());
        read(admin(), "PUT", "/api/team/" + old.id() + "/enabled", Map.of("enabled", false, "transferTo", heir.id()));
        assertFalse(db.sql("select enabled from accounts where id=?").param(old.id()).query(Boolean.class).single());
        assertEquals(heir.id(), db.sql("select owner_id from cases where id=?").param(caseId).query(Long.class).single());
    }

    @Test
    void transferenciaEmLote() throws Exception {
        User old = newUser("JURIDICO"), heir = newUser("JURIDICO");
        long client = newClient(old.id());
        newCase(client, old.id(), null);
        newCase(client, old.id(), null);
        var r = read(admin(), "POST", "/api/team/" + old.id() + "/transferencia", Map.of("toId", heir.id()));
        assertEquals(2, r.get("cases").asInt());
        assertEquals(0, db.sql("select count(*) from cases where owner_id=?").param(old.id()).query(Long.class).single());
        assertEquals(400, status(admin(), "POST", "/api/team/" + old.id() + "/transferencia", Map.of("toId", old.id())));
    }
}
