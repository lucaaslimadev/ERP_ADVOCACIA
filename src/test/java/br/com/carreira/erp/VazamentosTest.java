package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Jurídico B não vê nem age sobre dados da carteira do jurídico A (B3, B4, B5). */
class VazamentosTest extends ApiTest {
    @Test
    void conflitoNaoRevelaCarteiraAlheia() throws Exception {  // B3
        User a = newUser("JURIDICO"), b = newUser("JURIDICO");
        String party = "ParteSigilosa" + Long.toString(System.nanoTime(), 26).replaceAll("[0-9]", "x");
        long caseA = newCase(newClient(a.id()), a.id(), null);
        db.sql("insert into case_parties(case_id,name,document,kind) values(?,?,'11144477735','Parte contrária')").params(caseA, party).update();
        JsonNode seenByB = read(b, "GET", "/api/conflitos?termo=" + party.replace(" ", "%20"), null);
        JsonNode m = seenByB.get("matches").get(0);
        assertTrue(seenByB.get("alert").asText().contains("parte contrária"), "o alerta continua");
        assertTrue(m.get("case_id").isNull());
        assertEquals("", m.get("case_title").asText());
        assertEquals("", m.get("document").asText());
        assertFalse(m.get("detail").asText().contains("Cliente do processo"));
        JsonNode seenByA = read(a, "GET", "/api/conflitos?termo=" + party.replace(" ", "%20"), null);
        assertEquals(caseA, seenByA.get("matches").get(0).get("case_id").asLong());
    }

    @Test
    void parteContrariaNaoDevolveDadosDeClienteAlheio() throws Exception {  // B3
        User a = newUser("JURIDICO"), b = newUser("JURIDICO");
        long clientA = newClient(a.id());
        String name = db.sql("select name from clients where id=?").param(clientA).query(String.class).single();
        long caseB = newCase(newClient(b.id()), b.id(), null);
        JsonNode r = read(b, "POST", "/api/cases/" + caseB + "/parties", Map.of("name", name, "kind", "Parte contrária"));
        JsonNode c = r.get("conflicts").get(0);
        assertTrue(c.get("id").isNull());
        assertEquals("", c.get("document").asText());
    }

    @Test
    void naoRespondeWhatsAppDeAtendimentoAlheio() throws Exception {  // B4
        User a = newUser("JURIDICO"), b = newUser("JURIDICO");
        long request = db.sql("insert into client_requests(client_id,subject,message) values(?,'Dúvida','Oi') returning id")
            .param(newClient(a.id())).query(Long.class).single();
        assertEquals(404, status(b, "POST", "/api/support/" + request + "/whatsapp", Map.of("text", "resposta")));
        assertEquals(400, status(a, "POST", "/api/support/" + request + "/whatsapp", Map.of("text", "resposta")), "dono passa da checagem");
    }

    @Test
    void naoConsultaAssinaturaAlheia() throws Exception {  // B5
        User a = newUser("JURIDICO"), b = newUser("JURIDICO");
        long client = newClient(a.id());
        long doc = db.sql("insert into documents(case_id,name,mime_type) values(?,'Procuração.pdf','application/pdf') returning id")
            .param(newCase(client, a.id(), null)).query(Long.class).single();
        long request = db.sql("insert into esign_requests(external_id,title,document_id,client_id) values(?,'Procuração',?,?) returning id")
            .params(unique("zs"), doc, client).query(Long.class).single();
        assertEquals(404, status(b, "POST", "/api/assinaturas/" + request + "/atualizar", null));
        assertEquals(400, status(a, "POST", "/api/assinaturas/" + request + "/atualizar", null), "dono passa da checagem");
    }
}
