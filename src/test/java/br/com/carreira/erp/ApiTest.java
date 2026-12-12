package br.com.carreira.erp;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base dos testes de integração: Postgres real (Testcontainers), API pelo MockMvc e usuários de cada perfil.
 * O contêiner é compartilhado por todas as classes; cada teste cria os próprios dados com nomes únicos.
 */
@SpringBootTest(properties = {
    "ADMIN_EMAIL=admin@teste.local", "ADMIN_PASSWORD=senha-de-teste-123",
    "INTERNAL_QUEUE_DELAY_MS=600000", "MAIL_ENVIO_INTERVALO_MS=600000", "WHATSAPP_ENVIO_INTERVALO_MS=600000",
    "DJEN_AGENDADO=false", "DATAJUD_AGENDADO=false"})
@AutoConfigureMockMvc
abstract class ApiTest {
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17");

    static {
        POSTGRES.start();
    }

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    @Autowired ObjectMapper json;

    record User(long id, String email, String role) {}

    /** CPF válido e único para o teste. */
    static String cpf() {
        String base = String.format("%09d", (System.nanoTime() / 7 + SEQ.incrementAndGet() * 7919L) % 1_000_000_000L);
        for (int round = 0; round < 2; round++) {
            int sum = 0;
            for (int i = 0; i < base.length(); i++) sum += (base.charAt(i) - '0') * (base.length() + 1 - i);
            int dv = 11 - sum % 11;
            base += dv >= 10 ? 0 : dv;
        }
        return base;
    }

    static String unique(String prefix) {
        return prefix + "-" + System.nanoTime() + "-" + SEQ.incrementAndGet();
    }

    User admin() {
        long id = db.sql("select id from accounts where email='admin@teste.local'").query(Long.class).single();
        return new User(id, "admin@teste.local", "ADMIN");
    }

    User newUser(String role) {
        String email = unique(role.toLowerCase()) + "@teste.local";
        Long clientId = null;
        if (role.equals("CLIENTE")) clientId = newClient(null);
        long id = db.sql("insert into accounts(name,email,password_hash,role,client_id) values(?,?,?,?,?) returning id")
            .params("Usuário " + role, email, "x", role, clientId).query(Long.class).single();
        return new User(id, email, role);
    }

    long clientOf(User u) {
        return db.sql("select client_id from accounts where id=?").param(u.id()).query(Long.class).single();
    }

    long newClient(Long ownerId) {
        return db.sql("insert into clients(name,email,phone,owner_id) values(?,?,?,?) returning id")
            .params(unique("Cliente"), unique("c") + "@teste.local", "(14) 90000-0000", ownerId).query(Long.class).single();
    }

    long newCase(long clientId, long ownerId, String cnj) {
        return db.sql("insert into cases(client_id,owner_id,title,cnj,area) values(?,?,?,?,?) returning id")
            .params(clientId, ownerId, unique("Processo"), cnj == null ? "" : cnj, "Cível").query(Long.class).single();
    }

    long newTask(long caseId, String kind, java.time.LocalDate due) {
        return db.sql("insert into tasks(case_id,title,due_on,kind) values(?,?,?,?) returning id")
            .params(caseId, unique("Compromisso"), due, kind).query(Long.class).single();
    }

    /** CNJ válido e único (dígito verificador pelo módulo 97). */
    static String cnj() {
        long seq = (System.nanoTime() / 1000 + SEQ.incrementAndGet()) % 10_000_000L;
        String n = String.format("%07d", seq), year = "2026", j = "8", tr = "26", origin = "0079";
        java.math.BigInteger value = new java.math.BigInteger(n + year + j + tr + origin + "00");
        int dv = 98 - value.mod(java.math.BigInteger.valueOf(97)).intValue();
        return n + "-" + String.format("%02d", dv) + "." + year + "." + j + "." + tr + "." + origin;
    }

    MockHttpServletRequestBuilder as(User u, MockHttpServletRequestBuilder request) {
        long version = db.sql("select session_version from accounts where id=?").param(u.id()).query(Long.class).single();
        return request.with(user(u.email()).authorities(
            new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + u.role()),
            new org.springframework.security.core.authority.SimpleGrantedAuthority("SESSION_VERSION_" + version))).with(csrf());
    }

    MvcResult call(User u, String method, String path, Object body) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(method), path);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON)
            .content(body instanceof String s ? s : json.writeValueAsString(body));
        return mvc.perform(u == null ? request.with(csrf()) : as(u, request)).andReturn();
    }

    int status(User u, String method, String path, Object body) throws Exception {
        return call(u, method, path, body).getResponse().getStatus();
    }

    JsonNode read(User u, String method, String path, Object body) throws Exception {
        MvcResult result = call(u, method, path, body);
        int code = result.getResponse().getStatus();
        String text = result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        if (code >= 400) throw new AssertionError(method + " " + path + " -> " + code + " " + text + " " + result.getResponse().getErrorMessage());
        return text.isBlank() ? json.nullNode() : json.readTree(text);
    }
}
