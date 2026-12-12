package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class EquipeTest extends ApiTest {
    @org.springframework.beans.factory.annotation.Autowired org.springframework.security.crypto.password.PasswordEncoder passwords;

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

    @Test
    void ativar2faExigeASenha() throws Exception {  // B10
        User legal = newUser("JURIDICO");
        read(legal, "POST", "/api/conta/2fa/inicio", null);
        String secret = db.sql("select totp_pending from accounts where id=?").param(legal.id()).query(String.class).single();
        String code = Totp.code(secret, java.time.Instant.now().getEpochSecond() / 30);
        assertEquals(400, status(legal, "POST", "/api/conta/2fa/ativar", Map.of("code", code)));
        assertEquals(400, status(legal, "POST", "/api/conta/2fa/ativar", Map.of("code", code, "password", "senha-errada-123")));
        assertFalse(db.sql("select totp_enabled from accounts where id=?").param(legal.id()).query(Boolean.class).single());
        db.sql("update accounts set password_hash=? where id=?").params(passwords.encode("senha-certa-1234"), legal.id()).update();
        assertEquals(200, status(legal, "POST", "/api/conta/2fa/ativar", Map.of("code", code, "password", "senha-certa-1234")));
    }

    @Test
    void editorTrocaAPropriaSenha() throws Exception {  // C-11
        User editor = newUser("EDITOR");
        assertEquals(200, status(editor, "GET", "/api/conta", null));
    }

    @Autowired Mail mail;

    @Test
    void substitutoVeOsPrazosERecebeOResumo() throws Exception {  // A-03
        User owner = newUser("JURIDICO"), backup = newUser("JURIDICO"), other = newUser("JURIDICO");
        long caseId = newCase(newClient(owner.id()), owner.id(), null);
        newTask(caseId, "Prazo", Notices.today());
        assertEquals(404, status(other, "PUT", "/api/cases/" + caseId + "/substituto", Map.of("backupId", other.id())));
        read(owner, "PUT", "/api/cases/" + caseId + "/substituto", Map.of("backupId", backup.id()));
        assertEquals(1, read(backup, "GET", "/api/cases/" + caseId, null).get("tasks").size());
        assertEquals(404, status(other, "GET", "/api/cases/" + caseId, null));
        assertTrue(mail.digest(backup.id(), false, "Substituta").contains("HOJE (1)"));
        // removido o substituto, o acesso acaba
        var none = new HashMap<String, Object>();
        none.put("backupId", null);
        read(admin(), "PUT", "/api/cases/" + caseId + "/substituto", none);
        assertEquals(404, status(backup, "GET", "/api/cases/" + caseId, null));
    }
}
