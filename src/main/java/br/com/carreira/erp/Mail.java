package br.com.carreira.erp;

import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Envio de e-mail do escritório. Tudo passa pela fila mail_outbox (gravada na mesma transação do fato que gera o aviso)
 * e é entregue em segundo plano, com novas tentativas. Sem MAIL_SMTP_HOST configurado, nada é enfileirado.
 */
@Component
class Mail {
    private static final Logger LOG = Logger.getLogger(Mail.class.getName());
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");

    private final Store store;
    private final JavaMailSenderImpl sender;
    private final String from;
    private final String fromName;
    private final String publicBase;

    @org.springframework.beans.factory.annotation.Autowired
    private Alerts alerts;

    Mail(Store store,
         @Value("${MAIL_SMTP_HOST:}") String host,
         @Value("${MAIL_SMTP_PORT:587}") int port,
         @Value("${MAIL_SMTP_SEGURANCA:starttls}") String security,
         @Value("${MAIL_USERNAME:}") String username,
         @Value("${MAIL_PASSWORD:}") String password,
         @Value("${MAIL_FROM:}") String from,
         @Value("${MAIL_FROM_NAME:Danilo Carreira Advogados}") String fromName,
         @Value("${PUBLIC_BASE_URL:http://localhost:4201}") String publicBase) {
        this.store = store;
        this.from = from.isBlank() ? username : from;
        this.fromName = fromName;
        this.publicBase = publicBase.replaceFirst("/+$", "");
        if (host.isBlank()) {
            this.sender = null;
            return;
        }
        sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        sender.setDefaultEncoding("UTF-8");
        Properties props = sender.getJavaMailProperties();
        if (!username.isBlank()) {
            sender.setUsername(username);
            sender.setPassword(password);
            props.put("mail.smtp.auth", "true");
        }
        // starttls (porta 587, padrão), ssl (porta 465) ou nenhuma (só para servidor local de testes)
        if ("ssl".equalsIgnoreCase(security)) props.put("mail.smtp.ssl.enable", "true");
        else if ("starttls".equalsIgnoreCase(security)) {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }
        props.put("mail.smtp.connectiontimeout", "20000");
        props.put("mail.smtp.timeout", "30000");
        props.put("mail.smtp.writetimeout", "30000");
    }

    boolean configured() {
        return sender != null && !from.isBlank();
    }

    String from() {
        return from;
    }

    String link(String path) {
        return publicBase + path;
    }

    /** Enfileira um e-mail. Chame dentro da transação do fato que gera o aviso. */
    boolean queue(String to, String subject, String body) {
        if (!configured() || to == null || to.isBlank()) return false;
        store.write("insert into mail_outbox(recipient,subject,body) values(?,?,?)", to, limit(subject, 200), body);
        return true;
    }

    void sendNow(String to, String subject, String body) throws Exception {
        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
        helper.setFrom(new InternetAddress(from, fromName, "UTF-8"));
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(body + "\n\n—\nMensagem automática do ERP " + fromName + ". " + link("/"), false);
        sender.send(message);
    }

    @Scheduled(fixedDelayString = "${MAIL_ENVIO_INTERVALO_MS:60000}", initialDelay = 20000)
    void deliver() {
        if (!configured()) return;
        List<Map<String, Object>> pending = store.rows("""
            select id,recipient,subject,body,attempts from mail_outbox
            where sent_at is null and attempts < 6 and next_attempt_at <= now() order by id limit 20
            """);
        for (Map<String, Object> m : pending) {
            long id = ((Number) m.get("id")).longValue();
            try {
                sendNow((String) m.get("recipient"), (String) m.get("subject"), (String) m.get("body"));
                store.write("update mail_outbox set sent_at=now(), attempts=attempts+1, last_error=null where id=?", id);
            } catch (Exception error) {
                LOG.log(Level.WARNING, "Falha ao enviar e-mail " + id, error);
                store.write("""
                    update mail_outbox set attempts=attempts+1, next_attempt_at=now() + interval '5 minutes' * (attempts+1),
                        last_error=? where id=?
                    """, limit(String.valueOf(error.getMessage()), 300), id);
            }
        }
    }

    /** Resumo diário para cada advogado: prazos, intimações, movimentações e e-mails dos tribunais. */
    @Scheduled(cron = "${MAIL_RESUMO_CRON:0 0 7 * * MON-FRI}", zone = "America/Sao_Paulo")
    void dailyDigest() {
        if (!configured()) return;
        for (Map<String, Object> a : store.rows("""
                select id,name,email,role from accounts where enabled and notify_email and role in ('ADMIN','JURIDICO')
                """)) {
            String body = digest(((Number) a.get("id")).longValue(), "ADMIN".equals(a.get("role")), (String) a.get("name"));
            if (body != null) queue((String) a.get("email"), "Resumo do escritório · " + BR.format(Notices.today()), body);
        }
    }

    String digest(long accountId, boolean admin, String name) {
        LocalDate today = Notices.today();
        List<Map<String, Object>> tasks = store.rows("""
            select t.title,t.kind,t.due_on,t.due_time,c.title as case_title from tasks t join cases c on c.id=t.case_id
            where t.completed_at is null and t.due_on <= ?::date + 5 and (? or ?=any(array[c.owner_id,c.backup_id])) order by t.due_on, t.due_time nulls last, t.id
            """, today, admin, accountId);
        List<Map<String, Object>> notices = store.rows("""
            select n.cnj,n.court,n.made_available_on,n.term_starts_on,c.title as case_title from court_notices n
            left join oab_monitors m on m.id=n.monitor_id left join cases c on c.id=n.case_id
            where n.status='Pendente' and (? or m.account_id=? or ?=any(array[c.owner_id,c.backup_id])) order by n.term_starts_on, n.made_available_on limit ?
            """, admin, accountId, accountId, DIGEST_LIMIT);
        long noticeTotal = store.sql("""
            select count(*) from court_notices n
            left join oab_monitors m on m.id=n.monitor_id left join cases c on c.id=n.case_id
            where n.status='Pendente' and (? or m.account_id=? or ?=any(array[c.owner_id,c.backup_id]))
            """, admin, accountId, accountId).query(Long.class).single();
        List<Map<String, Object>> movements = store.rows("""
            select c.title, (length(u.description) - length(replace(u.description, '•', ''))) as total
            from updates u join cases c on c.id=u.case_id
            where u.created_at > now() - interval '24 hours' and u.description like 'Novas movimentações no tribunal%'
              and (? or ?=any(array[c.owner_id,c.backup_id])) order by c.title limit 40
            """, admin, accountId);
        List<Map<String, Object>> emails = store.rows("""
            select e.subject,e.cnj,c.title as case_title from inbound_emails e left join cases c on c.id=e.case_id
            where e.created_at > now() - interval '24 hours' and (? or ?=any(array[c.owner_id,c.backup_id])) order by e.received_at limit 30
            """, admin, accountId);
        List<String> problems = alerts == null ? List.of() : alerts.forAccount(accountId, admin);
        if (tasks.isEmpty() && notices.isEmpty() && movements.isEmpty() && emails.isEmpty() && problems.isEmpty()) return null;
        StringBuilder text = new StringBuilder("Bom dia, ").append(name.split("\\s+")[0]).append(".\nResumo de ")
            .append(BR.format(today)).append(":\n");
        if (!problems.isEmpty()) {
            text.append("\nATENÇÃO: INTEGRAÇÕES COM PROBLEMA (prazos podem não estar chegando)\n");
            problems.forEach(p -> text.append("• ").append(p).append("\n"));
        }
        // HOJE primeiro: é o que não pode passar. Atrasados e próximos vêm depois, limitados, com o total real.
        List<Map<String, Object>> late = tasks.stream().filter(t -> date(t.get("due_on")).isBefore(today)).toList();
        List<Map<String, Object>> next = tasks.stream().filter(t -> date(t.get("due_on")).isAfter(today)).toList();
        section(text, "HOJE", tasks.stream().filter(t -> date(t.get("due_on")).isEqual(today)).toList(), this::task);
        section(text, "ATRASADOS", late, late.size(), DIGEST_LIMIT, this::task);
        section(text, "PRÓXIMOS DIAS", next, next.size(), DIGEST_LIMIT, this::task);
        section(text, "INTIMAÇÕES DO DJEN AGUARDANDO ANÁLISE", notices, noticeTotal, DIGEST_LIMIT, n -> n.get("cnj") + " · " + n.get("court")
            + (n.get("case_title") == null ? " · sem processo no ERP" : " · " + n.get("case_title"))
            + " · prazo começa " + DAY.format(date(n.get("term_starts_on"))));
        section(text, "MOVIMENTAÇÕES NOVAS NOS TRIBUNAIS (DataJud)", movements, m -> m.get("title") + ": " + m.get("total") + " nova(s)");
        section(text, "E-MAILS DE TRIBUNAIS RECEBIDOS", emails, e -> e.get("subject") + " · "
            + (e.get("case_title") == null ? e.get("cnj") + " (sem processo no ERP)" : e.get("case_title")));
        return text.append("\nAbrir o ERP: ").append(link("/")).toString();
    }

    private String task(Map<String, Object> t) {
        return DAY.format(date(t.get("due_on"))) + (t.get("due_time") == null ? "" : " " + String.valueOf(t.get("due_time")).substring(0, 5))
            + " · " + t.get("kind") + ": " + t.get("title") + " · " + t.get("case_title");
    }

    /** Itens por seção no resumo; o restante aparece como "e mais N" com o total real. */
    static final int DIGEST_LIMIT = 30;

    private static void section(StringBuilder text, String title, List<Map<String, Object>> rows,
                                java.util.function.Function<Map<String, Object>, String> line) {
        section(text, title, rows, rows.size(), Integer.MAX_VALUE, line);
    }

    private static void section(StringBuilder text, String title, List<Map<String, Object>> rows, long total, int shown,
                                java.util.function.Function<Map<String, Object>, String> line) {
        if (rows.isEmpty()) return;
        text.append("\n").append(title).append(" (").append(total).append(")\n");
        rows.stream().limit(shown).forEach(row -> text.append("• ").append(line.apply(row)).append("\n"));
        long rest = total - Math.min(rows.size(), shown);
        if (rest > 0) text.append("• … e mais ").append(rest).append(" no ERP\n");
    }

    private static LocalDate date(Object value) {
        return value instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) value;
    }

    static String limit(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }
}
