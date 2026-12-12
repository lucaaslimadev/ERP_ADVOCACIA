package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Andamentos automáticos pela API pública do DataJud (CNJ). A base do CNJ traz metadados e movimentações,
 * não o conteúdo das peças, e costuma ter semanas de atraso em relação ao tribunal: serve como histórico.
 * Os prazos continuam vindo das intimações do DJEN (Notices).
 */
@RestController
@RequestMapping("/api")
class Datajud {
    private static final Logger LOG = Logger.getLogger(Datajud.class.getName());
    private static final String[] UF = {"", "ac", "al", "ap", "am", "ba", "ce", "df", "es", "go", "ma", "mt", "ms", "mg",
        "pa", "pb", "pr", "pe", "pi", "rj", "rn", "rs", "ro", "rr", "sc", "se", "sp", "to"};
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Store store;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private final String baseUrl;
    static String resolveKey(String configured) {
        return configured == null || configured.isBlank() ? "TXpyMllLSUJIOW84aDU4bldtY2M6ZnQxaTN0WkxRcENaanQzWU9aRGw2dw==" : configured.strip();
    }

    private final String apiKey;
    private final boolean scheduled;
    private final int batch;

    Datajud(Store store, ObjectMapper json, PlatformTransactionManager manager,
            @Value("${DATAJUD_URL:https://api-publica.datajud.cnj.jus.br}") String baseUrl,
            // chave pública divulgada pelo CNJ em datajud-wiki.cnj.jus.br/api-publica/acesso (conferida em 12/2026).
            // O CNJ troca a chave sem aviso: quando o DataJud responder 401/403, atualize DATAJUD_API_KEY no .env.
            @Value("${DATAJUD_API_KEY:}") String apiKey,
            @Value("${DATAJUD_AGENDADO:true}") boolean scheduled,
            @Value("${DATAJUD_LOTE:300}") int batch) {
        this.store = store;
        this.json = json;
        this.transaction = new TransactionTemplate(manager);
        this.baseUrl = baseUrl.replaceFirst("/+$", "");
        apiKey = resolveKey(apiKey);
        this.apiKey = apiKey.startsWith("APIKey ") ? apiKey : "APIKey " + apiKey;
        this.scheduled = scheduled;
        this.batch = batch;
    }

    /** Índice do DataJud a partir do segmento (J) e do tribunal (TR) do número CNJ. */
    static String alias(String cnj) {
        String digits = cnj.replaceAll("\\D", "");
        if (digits.length() != 20) return null;
        int segment = digits.charAt(13) - '0';
        int court = Integer.parseInt(digits.substring(14, 16));
        return switch (segment) {
            case 3 -> "stj";
            case 4 -> court >= 1 && court <= 6 ? "trf" + court : null;
            case 5 -> court == 0 ? "tst" : court <= 24 ? "trt" + court : null;
            case 6 -> court >= 1 && court < UF.length ? "tre-" + UF[court] : null;
            case 7 -> "stm";
            case 8 -> court == 7 ? "tjdft" : court >= 1 && court < UF.length ? "tj" + UF[court] : null;
            case 9 -> switch (court) { case 13 -> "tjmmg"; case 21 -> "tjmrs"; case 26 -> "tjmsp"; default -> null; };
            default -> null;
        };
    }

    record Result(int created, int total, Instant updatedAt) {}

    @PostMapping("/cases/{id}/datajud")
    Map<String, Object> refresh(Principal principal, @PathVariable long id) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO");
        Map<String, Object> c = store.accessibleCase(a, id);
        if (((String) c.get("cnj")).isBlank()) throw bad("Cadastre o número CNJ do processo para consultar o DataJud.");
        Result result = sync(id, (String) c.get("cnj"));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("created", result.created());
        body.put("total", result.total());
        body.put("updatedAt", result.updatedAt());
        return body;
    }

    @Scheduled(cron = "${DATAJUD_CRON:0 30 2 * * *}", zone = "America/Sao_Paulo")
    void scheduledSync() {
        if (!scheduled) return;
        List<Map<String, Object>> cases = store.rows("""
            select id,cnj from cases where cnj<>'' and status<>'Encerrado'
            order by datajud_checked_at nulls first, id limit ?
            """, batch);
        int failures = 0;
        String example = null;
        for (Map<String, Object> c : cases) {
            try {
                sync(((Number) c.get("id")).longValue(), (String) c.get("cnj"));
            } catch (ResponseStatusException error) {
                if (error.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS) {
                    LOG.warning("DataJud limitou as consultas; o restante fica para a próxima execução.");
                    break;
                }
                failures++;
                if (example == null) example = error.getReason();
            } catch (RuntimeException error) {
                failures++;
                if (example == null) example = error.getMessage();
                LOG.log(Level.FINE, "DataJud sem retorno para o processo " + c.get("id"), error);
            }
            pause(1000);
        }
        // Um resumo por execução em WARNING: antes as falhas ficavam em FINE e ninguém via (auditoria D6).
        if (failures > 0) LOG.warning("DataJud: " + failures + " de " + cases.size() + " processo(s) sem retorno. Exemplo: " + example);
    }

    /** Consulta o DataJud e grava as movimentações novas. Nas consultas seguintes à primeira, registra um andamento. */
    Result sync(long caseId, String cnj) {
        String index = alias(cnj);
        if (index == null) return fail(caseId, "Tribunal não disponível na API pública do DataJud.");
        List<JsonNode> hits;
        try {
            hits = search(index, cnj.replaceAll("\\D", ""));
        } catch (ResponseStatusException error) {
            fail(caseId, error.getReason());
            throw error;
        }
        if (hits.isEmpty()) {
            return fail(caseId, "Processo ainda não disponível no DataJud (a base do CNJ tem atraso ou o processo é sigiloso).");
        }
        return transaction.execute(status -> save(caseId, hits));
    }

    private Result fail(long caseId, String message) {
        store.write("update cases set datajud_checked_at=now(), datajud_error=? where id=?", message, caseId);
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private List<JsonNode> search(String index, String digits) {
        String body = "{\"size\":10,\"timeout\":\"50s\",\"query\":{\"match\":{\"numeroProcesso\":\"" + digits + "\"}}}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api_publica_" + index + "/_search"))
            .timeout(Duration.ofSeconds(90)).header("Authorization", apiKey).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "O DataJud recusou a chave pública. Confira a chave vigente na wiki do CNJ (DATAJUD_API_KEY).");
            }
            if (response.statusCode() == 429) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Limite de consultas do DataJud atingido. Tente de novo mais tarde.");
            }
            if (response.statusCode() == 502 || response.statusCode() == 503 || response.statusCode() == 504) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "O DataJud está instável no momento (HTTP " + response.statusCode() + "). Tente mais tarde.");
            }
            if (response.statusCode() != 200) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "O DataJud respondeu HTTP " + response.statusCode() + ". Tente mais tarde.");
            }
            List<JsonNode> hits = new ArrayList<>();
            json.readTree(response.body()).path("hits").path("hits").forEach(hit -> hits.add(hit.path("_source")));
            return hits;
        } catch (java.io.IOException error) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "O DataJud não respondeu a tempo. Tente mais tarde.");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Consulta interrompida.");
        }
    }

    private Result save(long caseId, List<JsonNode> hits) {
        boolean firstSync = store.row("select datajud_checked_at from cases where id=? for update", caseId)
            .get("datajud_checked_at") == null;
        JsonNode latest = hits.stream().max(Comparator.comparing(h -> h.path("dataHoraUltimaAtualizacao").asText(""))).orElseThrow();
        List<String[]> created = new ArrayList<>();
        int total = 0;
        for (JsonNode hit : hits) {
            String instance = hit.path("grau").asText("");
            for (JsonNode m : hit.path("movimentos")) {
                Instant when = instant(m.path("dataHora").asText(""));
                String name = m.path("nome").asText("").strip();
                if (when == null || name.isEmpty()) continue;
                total++;
                String complement = complements(m.path("complementosTabelados"));
                int inserted = store.write("""
                    insert into case_movements(case_id,code,name,complement,instance,happened_at) values(?,?,?,?,?,?)
                    on conflict (case_id,happened_at,code,name) do nothing
                    """, caseId, m.path("codigo").asInt(0), limit(name, 300), limit(complement, 1000), instance,
                    java.sql.Timestamp.from(when));
                if (inserted == 1) created.add(new String[]{when.toString(), name + (complement.isEmpty() ? "" : " (" + complement + ")")});
            }
        }
        Instant updated = instant(latest.path("dataHoraUltimaAtualizacao").asText(""));
        store.write("""
            update cases set court_class=?, court_organ=?, datajud_checked_at=now(), datajud_updated_at=?, datajud_error=null where id=?
            """, limit(latest.path("classe").path("nome").asText(""), 200), limit(latest.path("orgaoJulgador").path("nome").asText(""), 300),
            updated == null ? null : java.sql.Timestamp.from(updated), caseId);
        if (!firstSync && !created.isEmpty()) {
            created.sort(Comparator.comparing(item -> item[0]));
            StringBuilder text = new StringBuilder("Novas movimentações no tribunal (DataJud):");
            created.stream().limit(20).forEach(item -> text.append("\n• ")
                .append(BR.format(LocalDate.ofInstant(Instant.parse(item[0]), Notices.ZONE))).append(" – ").append(item[1]));
            if (created.size() > 20) text.append("\n… e mais ").append(created.size() - 20).append(".");
            store.insert("insert into updates(case_id,description,shared) values(?,?,false)", caseId, text.toString());
        }
        return new Result(created.size(), total, updated);
    }

    private static String complements(JsonNode list) {
        List<String> parts = new ArrayList<>();
        for (JsonNode c : list) {
            String text = c.path("nome").asText("").strip();
            String label = c.path("descricao").asText("").replace('_', ' ').strip();
            if (!text.isEmpty()) parts.add(label.isEmpty() ? text : label + ": " + text);
        }
        return String.join("; ", parts);
    }

    static Instant instant(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (RuntimeException ignored) {}
        try {
            return Instant.parse(value);
        } catch (RuntimeException ignored) {}
        try {
            return LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyyMMddHHmmss")).atZone(Notices.ZONE).toInstant();
        } catch (RuntimeException ignored) {}
        try {
            return LocalDateTime.parse(value).atZone(Notices.ZONE).toInstant();
        } catch (RuntimeException ignored) {}
        return null;
    }

    private static String limit(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
