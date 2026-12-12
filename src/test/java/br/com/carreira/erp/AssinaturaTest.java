package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** ZapSign falsa: GET /docs/{token}/ devolve a situação "verdadeira"; /arquivo/* serve o PDF. */
class AssinaturaTest extends ApiTest {
    static final ObjectMapper JSON = new ObjectMapper();
    static final Map<String, Map<String, Object>> DOCS = new ConcurrentHashMap<>();
    static final Map<String, byte[]> FILES = new ConcurrentHashMap<>();
    static final List<String> HITS = new java.util.concurrent.CopyOnWriteArrayList<>();
    static final HttpServer ZAPSIGN;

    static {
        try {
            ZAPSIGN = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            ZAPSIGN.createContext("/", x -> {
                String path = x.getRequestURI().getPath();
                HITS.add(path);
                byte[] out;
                if (path.startsWith("/docs/")) out = JSON.writeValueAsBytes(DOCS.getOrDefault(path.split("/")[2], Map.of()));
                else out = FILES.getOrDefault(path, new byte[0]);
                x.sendResponseHeaders(200, out.length);
                x.getResponseBody().write(out);
                x.close();
            });
            ZAPSIGN.start();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String base() {
        return "http://127.0.0.1:" + ZAPSIGN.getAddress().getPort();
    }

    @DynamicPropertySource
    static void zapsign(DynamicPropertyRegistry registry) {
        registry.add("ZAPSIGN_API_TOKEN", () -> "token-falso");
        registry.add("ZAPSIGN_URL", AssinaturaTest::base);
        registry.add("ZAPSIGN_WEBHOOK_TOKEN", () -> "webhook-falso");
    }

    long contract(String external) {
        User lawyer = newUser("JURIDICO");
        long client = newClient(lawyer.id());
        long contract = db.sql("insert into contracts(client_id,description,total,status) values(?,'Honorários',1000,'Aguardando assinatura') returning id")
            .param(client).query(Long.class).single();
        db.sql("insert into esign_requests(external_id,title,contract_id,client_id) values(?,'Contrato',?,?)")
            .params(external, contract, client).update();
        return contract;
    }

    void webhook(Map<String, Object> event) throws Exception {
        mvc.perform(MockMvcRequestBuilders.post("/api/public/webhooks/zapsign").header("X-Webhook-Token", "webhook-falso")
            .contentType("application/json").content(JSON.writeValueAsBytes(event)));
    }

    String status(long contract) {
        return db.sql("select status from contracts where id=?").param(contract).query(String.class).single();
    }

    @Test
    void avisoForjadoNaoAssinaNemBaixaUrlInterna() throws Exception {  // F6
        String token = unique("doc");
        long contract = contract(token);
        DOCS.put(token, Map.of("token", token, "status", "pending"));
        webhook(Map.of("token", token, "status", "signed", "event_type", "doc_signed", "signed_file", base() + "/interno/segredo"));
        assertEquals("Aguardando assinatura", status(contract));
        assertFalse(HITS.contains("/interno/segredo"), "a URL do aviso nunca é baixada");
    }

    @Test
    void arquivoQueNaoEPdfNaoAssina() throws Exception {
        String token = unique("doc");
        long contract = contract(token);
        FILES.put("/arquivo/" + token, "<html>não é pdf</html>".getBytes());
        DOCS.put(token, Map.of("token", token, "status", "signed", "signed_file", base() + "/arquivo/" + token));
        webhook(Map.of("token", token));
        assertEquals("Aguardando assinatura", status(contract));
    }

    @Test
    void assinaturaConfirmadaPelaApiGravaOPdf() throws Exception {
        String token = unique("doc");
        long contract = contract(token);
        FILES.put("/arquivo/" + token, Pdfs.fromText("Contrato", "Assinado"));
        DOCS.put(token, Map.of("token", token, "status", "signed", "signed_file", base() + "/arquivo/" + token));
        webhook(Map.of("token", token, "event_type", "doc_signed"));
        assertEquals("Assinado", status(contract));
    }

    @Test
    void falhaNoMeioDesfazTudoEOReenvioGrava() throws Exception {  // D5
        String token = unique("doc");
        User lawyer = newUser("JURIDICO");
        long client = newClient(lawyer.id());
        long caseId = newCase(client, lawyer.id(), null);
        long contract = db.sql("""
            insert into contracts(client_id,case_id,description,total,status) values(?,?,'Honorários',1000,'Aguardando assinatura') returning id""")
            .params(client, caseId).query(Long.class).single();
        db.sql("insert into esign_requests(external_id,title,contract_id,client_id) values(?,'Contrato',?,?)").params(token, contract, client).update();
        FILES.put("/arquivo/" + token, Pdfs.fromText("Contrato", "Assinado"));
        DOCS.put(token, Map.of("token", token, "status", "signed", "signed_file", base() + "/arquivo/" + token));
        // a cópia do contrato no processo falha (simula erro no meio das gravações)
        db.sql("""
            create or replace function falha_documento() returns trigger language plpgsql as $$
            begin if new.case_id = %d then raise exception 'falha simulada'; end if; return new; end $$""".formatted(caseId)).update();
        db.sql("create trigger falha_documento before insert on documents for each row execute function falha_documento()").update();
        try {
            webhook(Map.of("token", token));
        } catch (Exception expected) {
            // o erro sobe para a ZapSign, que reenvia o aviso depois
        } finally {
            db.sql("drop trigger falha_documento on documents").update();
        }
        assertEquals("Aguardando assinatura", status(contract), "nada pela metade");
        assertTrue(db.sql("select signed_at is null from esign_requests where external_id=?").param(token).query(Boolean.class).single());
        webhook(Map.of("token", token));
        assertEquals("Assinado", status(contract));
        assertEquals(1, db.sql("select count(*) from documents where case_id=?").param(caseId).query(Long.class).single());
    }
}
