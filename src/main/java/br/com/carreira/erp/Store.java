package br.com.carreira.erp;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class Store {
    record Account(long id, String name, String email, String role, Long clientId) {
        boolean is(String... roles) {
            return List.of(roles).contains(role);
        }

        void require(String... roles) {
            if (!is(roles)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso restrito.");
        }
    }

    final JdbcClient db;

    Store(JdbcClient db) {
        this.db = db;
    }

    JdbcClient.StatementSpec sql(String statement, Object... params) {
        return db.sql(statement).params(params);
    }

    List<Map<String, Object>> rows(String statement, Object... params) {
        return sql(statement, params).query().listOfRows();
    }

    Map<String, Object> row(String statement, Object... params) {
        return rows(statement, params).stream().findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Registro não encontrado."));
    }

    long insert(String statement, Object... params) {
        return sql(statement + " returning id", params).query(Long.class).single();
    }

    int write(String statement, Object... params) {
        return sql(statement, params).update();
    }

    Account account(String email) {
        Account actor = sql("select * from accounts where email=? and enabled", email)
            .query((r, i) -> new Account(r.getLong("id"), r.getString("name"), r.getString("email"),
                r.getString("role"), r.getObject("client_id", Long.class)))
            .optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sessão encerrada."));
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            sql("select set_config('erp.actor',?,true)",Long.toString(actor.id())).query(String.class).single();
        }
        return actor;
    }

    void lockClientEmail(String email) {
        sql("select pg_advisory_xact_lock(hashtext(?))", email).query().singleRow();
    }

    void audit(Account a, String action, String entity, long id) {
        write("insert into audit(account_id,action,entity,entity_id) values (?,?,?,?)",
            a == null ? null : a.id(), action, entity, id);
    }

    Map<String, Object> accessibleCase(Account a, long id) {
        return switch (a.role()) {
            case "ADMIN" -> row("select * from cases where id=?", id);
            case "JURIDICO" -> row("select * from cases where id=? and ?=any(array[owner_id,backup_id])", id, a.id());
            case "CLIENTE" -> row("select * from cases where id=? and client_id=? and shared", id, a.clientId());
            default -> throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso restrito.");
        };
    }

    static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    static String optional(String value, int max) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.length() > max) throw bad("O texto excede o limite de " + max + " caracteres.");
        return normalized;
    }

    static String required(String value, int max) {
        String normalized = optional(value, max);
        if (normalized.isBlank()) throw bad("Preencha os campos obrigatórios.");
        return normalized;
    }

    static String email(String value) {
        String normalized = required(value, 254).toLowerCase(Locale.ROOT);
        if (!normalized.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw bad("Informe um e-mail válido.");
        return normalized;
    }

    static String password(String value) {
        if (value == null || value.length() < 12 || value.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw bad("Use uma senha de pelo menos 12 caracteres e até 72 bytes.");
        }
        return value;
    }

    static BigDecimal money(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.scale() > 2
            || value.compareTo(new BigDecimal("999999999999.99")) > 0) {
            throw bad("Informe um valor positivo com até duas casas decimais.");
        }
        return value;
    }

    /** Data dentro de uma janela razoável em torno de hoje (evita prazo em 1999 ou recebimento em 2099; auditoria A-09). */
    static java.time.LocalDate within(java.time.LocalDate value, String what, int yearsBack, int yearsAhead) {
        java.time.LocalDate today = Notices.today();
        if (value.isBefore(today.minusYears(yearsBack)) || value.isAfter(today.plusYears(yearsAhead))) {
            throw bad(what + " fora do período aceito (" + today.minusYears(yearsBack).getYear() + " a "
                + today.plusYears(yearsAhead).getYear() + "). Confira o ano.");
        }
        return value;
    }

    /** Data que não pode estar no futuro (recebimento, pagamento). */
    static java.time.LocalDate notFuture(java.time.LocalDate value, String what) {
        if (value.isAfter(Notices.today())) throw bad(what + " não pode ser no futuro.");
        return within(value, what, 5, 0);
    }

    static String choice(String value, String... options) {
        if (value == null || !List.of(options).contains(value)) throw bad("Selecione uma opção válida.");
        return value;
    }

    static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String paymentUrl(String value) {
        String text = optional(value, 2048);
        if (text.isEmpty()) return null;
        URI uri;
        try {
            uri = URI.create(text);
        } catch (IllegalArgumentException e) {
            throw bad("Informe um link de cobrança HTTPS válido.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null) {
            throw bad("Informe um link de cobrança HTTPS válido.");
        }
        return uri.toString();
    }
}
