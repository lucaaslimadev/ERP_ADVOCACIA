package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AlertasTest extends ApiTest {
    @Autowired Mail mail;

    static boolean mentions(JsonNode alerts, String text) {
        for (JsonNode a : alerts) if (a.asText().contains(text)) return true;
        return false;
    }

    @Test
    void falhaDoDjenApareceParaODonoEOAdmin() throws Exception {  // A-06
        User owner = newUser("JURIDICO"), other = newUser("JURIDICO");
        String oab = String.valueOf(100_000 + System.nanoTime() % 899_999);
        db.sql("insert into oab_monitors(account_id,oab_number,oab_uf,last_error) values(?,?,'SP','O DJEN respondeu com erro 403.')")
            .params(owner.id(), oab).update();
        assertTrue(mentions(read(owner, "GET", "/api/work", null).get("alerts"), "OAB " + oab));
        assertTrue(mentions(read(admin(), "GET", "/api/work", null).get("alerts"), "OAB " + oab));
        assertFalse(mentions(read(other, "GET", "/api/work", null).get("alerts"), "OAB " + oab));
        String digest = mail.digest(owner.id(), false, "Fulana");
        assertTrue(digest.contains("INTEGRAÇÕES COM PROBLEMA") && digest.contains("OAB " + oab), "também no resumo");
    }

    @Test
    void oabSemBuscaHaMaisDeUmDiaEntraNoAlerta() throws Exception {
        User owner = newUser("JURIDICO");
        String oab = String.valueOf(100_000 + System.nanoTime() % 899_999);
        db.sql("insert into oab_monitors(account_id,oab_number,oab_uf,last_sync_at) values(?,?,'SP',now() - interval '30 hours')")
            .params(owner.id(), oab).update();
        assertTrue(mentions(read(owner, "GET", "/api/work", null).get("alerts"), "sem busca há mais de"));
    }

    @Test
    void emailsNaoEnviadosEntramNoAlerta() throws Exception {
        db.sql("insert into mail_outbox(recipient,subject,body,attempts,last_error) values('x@teste.local','s','b',2,'Connection refused')").update();
        assertTrue(mentions(read(admin(), "GET", "/api/work", null).get("alerts"), "Envio de e-mails (SMTP)"));
    }
}
