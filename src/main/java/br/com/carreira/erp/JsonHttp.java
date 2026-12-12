package br.com.carreira.erp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Chamadas JSON às integrações externas (Asaas, ZapSign, WhatsApp), com mensagens de erro legíveis. */
final class JsonHttp {
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    private JsonHttp() {}

    static JsonNode call(ObjectMapper json, String service, String method, String url, Map<String, String> headers, Object body) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(40))
                .header("Accept", "application/json").header("User-Agent", "ERP-Juridico");
            headers.forEach(request::header);
            if (body == null) request.method(method, HttpRequest.BodyPublishers.noBody());
            else request.header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            HttpResponse<String> response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode node = response.body() == null || response.body().isBlank() ? json.createObjectNode() : json.readTree(response.body());
            if (response.statusCode() >= 400) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, service + " recusou a operação: " + message(node, response.statusCode()));
            }
            return node;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, service + " não respondeu.");
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, service + " não respondeu. Tente novamente em instantes.");
        }
    }

    /** Baixa um arquivo http(s) com limite de tamanho (lê no máximo maxBytes; acima disso, falha). */
    static byte[] download(String url, int maxBytes) {
        URI uri = URI.create(url);
        if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme())) throw new IllegalStateException("Endereço inválido.");
        try {
            HttpResponse<java.io.InputStream> response = CLIENT.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60)).build(),
                HttpResponse.BodyHandlers.ofInputStream());
            try (java.io.InputStream in = response.body()) {
                if (response.statusCode() >= 400) throw new IllegalStateException("HTTP " + response.statusCode());
                byte[] bytes = in.readNBytes(maxBytes + 1);
                if (bytes.length > maxBytes) throw new IllegalStateException("Arquivo maior que o limite.");
                return bytes;
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao baixar " + url, e);
        }
    }

    private static String message(JsonNode node, int status) {
        if (node.path("errors").isArray() && !node.path("errors").isEmpty()) return node.path("errors").get(0).path("description").asText();
        if (node.path("error").isObject()) return node.path("error").path("message").asText();
        if (node.hasNonNull("detail")) return node.path("detail").asText();
        if (node.hasNonNull("message")) return node.path("message").asText();
        return "HTTP " + status;
    }

    static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }

    static String digits(Object value) {
        return value == null ? "" : value.toString().replaceAll("\\D", "");
    }
}
