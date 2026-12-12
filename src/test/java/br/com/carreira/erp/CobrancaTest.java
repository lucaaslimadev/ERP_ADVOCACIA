package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Asaas falso dentro do teste: conta cobranças e notas, com atraso no POST para expor corridas. */
class CobrancaTest extends ApiTest {
    static final ObjectMapper JSON = new ObjectMapper();
    static final Map<String, ObjectNode> PAYMENTS = new ConcurrentHashMap<>();
    static final List<String> NOTES = new CopyOnWriteArrayList<>();
    static final Map<String, String> NOTE_STATUS = new ConcurrentHashMap<>();
    static final AtomicInteger SEQ = new AtomicInteger();
    static final HttpServer ASAAS;

    static {
        try {
            ASAAS = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            ASAAS.setExecutor(Executors.newCachedThreadPool());
            ASAAS.createContext("/", CobrancaTest::handle);
            ASAAS.start();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void asaas(DynamicPropertyRegistry registry) {
        registry.add("ASAAS_API_KEY", () -> "chave-falsa");
        registry.add("ASAAS_URL", () -> "http://127.0.0.1:" + ASAAS.getAddress().getPort());
        registry.add("ASAAS_WEBHOOK_TOKEN", () -> "token-falso");
        registry.add("NFSE_SERVICO_CODIGO", () -> "17.14");
        registry.add("NFSE_AUTOMATICA", () -> "true");
    }

    static void handle(HttpExchange x) throws java.io.IOException {
        String path = x.getRequestURI().getPath(), method = x.getRequestMethod();
        String query = x.getRequestURI().getQuery() == null ? "" : x.getRequestURI().getQuery();
        byte[] raw = x.getRequestBody().readAllBytes();
        JsonNode body = JSON.readTree(raw.length == 0 ? "{}".getBytes() : raw);
        Object out;
        if (path.equals("/customers")) out = Map.of("id", "cus_" + SEQ.incrementAndGet());
        else if (path.equals("/payments") && method.equals("GET")) {
            String ref = query.replaceAll(".*externalReference=([^&]*).*", "$1");
            out = Map.of("data", PAYMENTS.values().stream().filter(p -> p.path("externalReference").asText().equals(ref)).toList());
        } else if (path.equals("/payments") && method.equals("POST")) {
            pause(400);
            ObjectNode p = ((ObjectNode) body).deepCopy();
            String id = "pay_" + SEQ.incrementAndGet();
            p.put("id", id).put("status", "PENDING").put("invoiceUrl", "https://asaas.test/i/" + id);
            PAYMENTS.put(id, p);
            out = p;
        } else if (path.endsWith("/pixQrCode")) out = Map.of("payload", "pix", "encodedImage", "img");
        else if (path.equals("/invoices") && method.equals("POST")) {
            String id = "inv_" + SEQ.incrementAndGet();
            NOTES.add(id);
            NOTE_STATUS.put(id, "SCHEDULED");
            out = Map.of("id", id, "status", "SCHEDULED");
        } else if (path.matches("/invoices/[^/]+/cancel")) {
            String id = path.split("/")[2];
            NOTE_STATUS.put(id, "CANCELED");
            out = Map.of("id", id, "status", "PROCESSING_CANCELLATION");
        } else out = Map.of();
        byte[] bytes = JSON.writeValueAsBytes(out);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(200, bytes.length);
        x.getResponseBody().write(bytes);
        x.close();
    }

    static void pause(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    long invoice(BigDecimal amount) {
        User lawyer = newUser("JURIDICO");
        long client = newClient(lawyer.id());
        db.sql("update clients set document=? where id=?").params(cpf(), client).update();
        long contract = db.sql("insert into contracts(client_id,description,total,status) values(?,'Honorários',?,'Ativo') returning id")
            .params(client, amount).query(Long.class).single();
        return db.sql("insert into invoices(contract_id,installment,amount,due_on) values(?,1,?,current_date + 10) returning id")
            .params(contract, amount).query(Long.class).single();
    }

    long charges(long invoice) {
        return PAYMENTS.values().stream().filter(p -> p.path("externalReference").asText().equals("parcela-" + invoice)).count();
    }

    @Test
    void duasRequisicoesSimultaneasGeramUmaCobrancaSo() throws Exception {  // F2
        long inv = invoice(new BigDecimal("500.00"));
        User admin = admin();
        var pool = Executors.newFixedThreadPool(2);
        var a = pool.submit(() -> status(admin, "POST", "/api/invoices/" + inv + "/cobranca", null));
        var b = pool.submit(() -> status(admin, "POST", "/api/invoices/" + inv + "/cobranca", null));
        List<Integer> codes = List.of(a.get(), b.get());
        assertEquals(1, charges(inv), "uma cobrança no Asaas " + codes);
        assertTrue(codes.contains(200) && codes.contains(400), "a segunda recebe 'já tem cobrança': " + codes);
    }

    @Test
    void reaproveitaCobrancaCriadaNumaTentativaInterrompida() throws Exception {  // F2/F10
        long inv = invoice(new BigDecimal("300.00"));
        ObjectNode ghost = JSON.createObjectNode().put("id", "pay_fantasma_" + inv).put("status", "PENDING")
            .put("externalReference", "parcela-" + inv).put("value", 300.00);
        PAYMENTS.put(ghost.get("id").asText(), ghost);
        read(admin(), "POST", "/api/invoices/" + inv + "/cobranca", null);
        assertEquals(1, charges(inv));
        assertEquals("pay_fantasma_" + inv, db.sql("select charge_id from invoices where id=?").param(inv).query(String.class).single());
    }

    @Test
    void pagamentoDeCobrancaNaoRegistradaEntraNaParcela() throws Exception {  // F10
        long inv = invoice(new BigDecimal("200.00"));
        Map<String, Object> event = Map.of("event", "PAYMENT_RECEIVED", "payment", Map.of("id", "pay_orfa_" + inv,
            "externalReference", "parcela-" + inv, "value", 200.00, "billingType", "PIX", "status", "RECEIVED"));
        webhook(event);
        assertEquals(new BigDecimal("200.00"),
            db.sql("select paid from invoice_balances where id=?").param(inv).query(BigDecimal.class).single());
    }

    void webhook(Map<String, Object> event) throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/public/webhooks/asaas")
                .header("asaas-access-token", "token-falso").contentType("application/json").content(JSON.writeValueAsBytes(event)))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
    }

    Map<String, Object> paid(long inv, String charge, double value) {
        return Map.of("event", "PAYMENT_RECEIVED", "payment", Map.of("id", charge, "externalReference", "parcela-" + inv,
            "value", value, "billingType", "PIX", "status", "RECEIVED"));
    }

    long notes(long inv) {
        return db.sql("select count(*) from fiscal_notes where invoice_id=?").param(inv).query(Long.class).single();
    }

    @Test
    void pagamentoParcialNaoGeraNota() throws Exception {  // F3
        long inv = invoice(new BigDecimal("1000.00"));
        webhook(paid(inv, "pay_parcial_" + inv, 0.01));
        assertEquals(0, notes(inv), "R$ 0,01 de R$ 1.000 não emite nota");
        db.sql("insert into receipts(invoice_id,amount,method,paid_on) values(?,999.99,'Pix',current_date)").param(inv).update();
        webhook(paid(inv, "pay_resto_" + inv, 999.99));
        assertEquals(1, notes(inv), "quitada, a nota sai");
    }

    @Test
    void estornoCancelaANota() throws Exception {  // F5
        long inv = invoice(new BigDecimal("400.00"));
        String charge = "pay_estorno_" + inv;
        webhook(paid(inv, charge, 400.00));
        assertEquals(1, notes(inv));
        webhook(Map.of("event", "PAYMENT_REFUNDED", "payment", Map.of("id", charge, "externalReference", "parcela-" + inv,
            "value", 400.00, "status", "REFUNDED")));
        assertEquals("Cancelando", db.sql("select status from fiscal_notes where invoice_id=?").param(inv).query(String.class).single());
        String external = db.sql("select external_id from fiscal_notes where invoice_id=?").param(inv).query(String.class).single();
        assertEquals("CANCELED", NOTE_STATUS.get(external), "o Asaas recebeu o pedido de cancelamento");
    }
}
