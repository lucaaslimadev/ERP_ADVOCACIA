package br.com.carreira.erp;

import jakarta.mail.Address;
import jakarta.mail.FetchProfile;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.UIDFolder;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.search.ComparisonTerm;
import jakarta.mail.search.ReceivedDateTerm;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lê a caixa de entrada do escritório (IMAP, somente leitura: nada é marcado como lido nem apagado) e procura números
 * CNJ válidos nos e-mails, como os avisos "push" dos tribunais. Cada e-mail com processo do ERP vira andamento interno;
 * se falar em intimação, citação, audiência ou prazo, também gera a tarefa "Conferir e-mail" na agenda.
 * E-mails sem número CNJ são ignorados e não ficam gravados.
 */
@Component
class Inbox {
    private static final Logger LOG = Logger.getLogger(Inbox.class.getName());
    static final Pattern CNJ = Pattern.compile("(?<![\\d.-])(\\d{7})-?(\\d{2})\\.?(\\d{4})\\.?(\\d)\\.?(\\d{2})\\.?(\\d{4})(?![\\d])");
    private static final Pattern URGENT = Pattern.compile("(?iu)intima|cita[çc][ãa]o|citad|audi[êe]ncia|prazo|mandado|senten[çc]a|decis[ãa]o");
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    record Settings(String host, int port, boolean ssl, String username, String password, String folder) {
        boolean configured() {
            return !host.isBlank() && !username.isBlank();
        }
    }

    record Incoming(String key, String sender, String subject, String text, Instant receivedAt, Set<String> cnjs) {}

    record Batch(long uidValidity, long lastUid, List<Incoming> messages) {}

    private final Store store;
    private final Mail mail;
    private final TransactionTemplate transaction;
    private final Settings settings;

    Inbox(Store store, Mail mail, PlatformTransactionManager manager,
          @Value("${MAIL_IMAP_HOST:}") String host,
          @Value("${MAIL_IMAP_PORT:993}") int port,
          @Value("${MAIL_IMAP_SSL:true}") boolean ssl,
          @Value("${MAIL_IMAP_USERNAME:${MAIL_USERNAME:}}") String username,
          @Value("${MAIL_IMAP_PASSWORD:${MAIL_PASSWORD:}}") String password,
          @Value("${MAIL_IMAP_FOLDER:INBOX}") String folder) {
        this.store = store;
        this.mail = mail;
        this.transaction = new TransactionTemplate(manager);
        this.settings = new Settings(host, port, ssl, username, password, folder);
    }

    boolean configured() {
        return settings.configured();
    }

    @Scheduled(fixedDelayString = "${MAIL_IMAP_INTERVALO_MS:300000}", initialDelay = 30000)
    void poll() {
        if (!configured()) return;
        Map<String, Object> state = store.row("select uid_validity,last_uid from mailbox_state where id=1");
        try {
            Batch batch = fetch(settings, (Long) state.get("uid_validity"), (Long) state.get("last_uid"), mail.from(), 300);
            transaction.executeWithoutResult(status -> {
                batch.messages().forEach(this::save);
                store.write("update mailbox_state set uid_validity=?, last_uid=?, last_check_at=now(), last_error=null where id=1",
                    batch.uidValidity(), batch.lastUid());
            });
        } catch (Exception error) {
            LOG.log(Level.WARNING, "Falha ao ler a caixa de e-mail", error);
            store.write("update mailbox_state set last_check_at=now(), last_error=? where id=1",
                Mail.limit("Não foi possível ler a caixa de e-mail: " + error.getMessage(), 300));
        }
    }

    /**
     * Busca as mensagens novas desde o último UID lido. Na primeira leitura (ou se a caixa foi recriada) considera
     * apenas os últimos 7 dias. Não altera a caixa.
     */
    static Batch fetch(Settings s, Long knownValidity, Long lastUid, String ownAddress, int max) throws Exception {
        Properties props = new Properties();
        String protocol = s.ssl() ? "imaps" : "imap";
        props.put("mail." + protocol + ".connectiontimeout", "20000");
        props.put("mail." + protocol + ".timeout", "60000");
        Session session = Session.getInstance(props);
        try (jakarta.mail.Store imap = session.getStore(protocol)) {
            imap.connect(s.host(), s.port(), s.username(), s.password());
            Folder folder = imap.getFolder(s.folder());
            folder.open(Folder.READ_ONLY);
            try {
                UIDFolder uids = (UIDFolder) folder;
                long validity = uids.getUIDValidity();
                boolean restart = knownValidity == null || lastUid == null || validity != knownValidity;
                long from = restart ? 0 : lastUid;
                Message[] messages = restart
                    ? folder.search(new ReceivedDateTerm(ComparisonTerm.GE, Date.from(Instant.now().minus(7, ChronoUnit.DAYS))))
                    : uids.getMessagesByUID(lastUid + 1, UIDFolder.LASTUID);
                FetchProfile profile = new FetchProfile();
                profile.add(FetchProfile.Item.ENVELOPE);
                profile.add(UIDFolder.FetchProfileItem.UID);
                folder.fetch(messages, profile);
                long highest = from;
                List<Incoming> found = new ArrayList<>();
                for (Message message : messages) {
                    long uid = uids.getUID(message);
                    if (uid <= from) continue;
                    if (found.size() >= max) break;
                    highest = Math.max(highest, uid);
                    String sender = sender(message);
                    if (!ownAddress.isBlank() && sender.toLowerCase(Locale.ROOT).contains(ownAddress.toLowerCase(Locale.ROOT))) continue;
                    String subject = message.getSubject() == null ? "" : message.getSubject().strip();
                    String text = text(message, 0);
                    Set<String> cnjs = cnjs(subject + "\n" + text);
                    if (cnjs.isEmpty()) continue;
                    String id = message instanceof MimeMessage mime && mime.getMessageID() != null ? mime.getMessageID() : validity + ":" + uid;
                    Date received = message.getReceivedDate() != null ? message.getReceivedDate() : message.getSentDate();
                    found.add(new Incoming(Mail.limit(id, 300), sender, Mail.limit(subject, 300), text,
                        received == null ? Instant.now() : received.toInstant(), cnjs));
                }
                if (restart || found.size() < max) {
                    long next = uids.getUIDNext();
                    if (next > 0 && found.size() < max) highest = Math.max(highest, next - 1);
                }
                return new Batch(validity, highest, found);
            } finally {
                folder.close(false);
            }
        }
    }

    private void save(Incoming message) {
        for (String cnj : message.cnjs()) {
            List<Long> inserted = store.sql("""
                insert into inbound_emails(message_key,cnj,sender,subject,snippet,received_at) values(?,?,?,?,?,?)
                on conflict (message_key,cnj) do nothing returning id
                """, message.key(), cnj, Mail.limit(message.sender(), 200), message.subject(),
                Mail.limit(message.text(), 1500), java.sql.Timestamp.from(message.receivedAt())).query(Long.class).list();
            if (inserted.isEmpty()) continue;
            long id = inserted.getFirst();
            List<Map<String, Object>> match = store.rows("select id from cases where cnj=?", cnj);
            if (match.isEmpty()) continue;
            long caseId = ((Number) match.getFirst().get("id")).longValue();
            String when = BR.format(message.receivedAt().atZone(Notices.ZONE));
            store.insert("insert into updates(case_id,description,shared) values(?,?,false)", caseId,
                "E-mail recebido de " + message.sender() + " em " + when + ": " + message.subject()
                    + (message.text().isBlank() ? "" : "\n\n" + Mail.limit(message.text(), 1200)));
            Long task = null;
            if (URGENT.matcher(message.subject() + " " + Mail.limit(message.text(), 3000)).find()) {
                task = store.insert("insert into tasks(case_id,title,due_on,kind) values(?,?,?,'Tarefa')", caseId,
                    Mail.limit("Conferir e-mail do tribunal: " + message.subject(), 180), LocalDate.ofInstant(message.receivedAt(), Notices.ZONE));
            }
            store.write("update inbound_emails set case_id=?, task_id=? where id=?", caseId, task, id);
            store.audit(null, "E-mail do tribunal vinculado", "Processo", caseId);
        }
    }

    /** Números CNJ com dígito verificador válido (evita confundir com telefones, CPFs etc.). */
    static Set<String> cnjs(String text) {
        Set<String> found = new LinkedHashSet<>();
        Matcher m = CNJ.matcher(text);
        while (m.find()) {
            String digits = m.group(1) + m.group(2) + m.group(3) + m.group(4) + m.group(5) + m.group(6);
            if (validCnj(digits)) {
                found.add(m.group(1) + "-" + m.group(2) + "." + m.group(3) + "." + m.group(4) + "." + m.group(5) + "." + m.group(6));
            }
        }
        return found;
    }

    static boolean validCnj(String digits) {
        if (digits.length() != 20) return false;
        BigInteger n = new BigInteger(digits.substring(0, 7) + digits.substring(9) + "00");
        int check = 98 - n.mod(BigInteger.valueOf(97)).intValue();
        return check == Integer.parseInt(digits.substring(7, 9));
    }

    private static String sender(Message message) throws Exception {
        Address[] from = message.getFrom();
        if (from == null || from.length == 0) return "";
        return from[0] instanceof InternetAddress address
            ? (address.getPersonal() == null ? "" : address.getPersonal() + " ") + "<" + address.getAddress() + ">"
            : from[0].toString();
    }

    /** Texto da mensagem: prefere text/plain; converte HTML em texto. Limitado a 50 mil caracteres. */
    static String text(Part part, int depth) throws Exception {
        if (depth > 5) return "";
        if (part.isMimeType("text/plain")) return Mail.limit(String.valueOf(part.getContent()), 50000).strip();
        if (part.isMimeType("text/html")) return Notices.plain(String.valueOf(part.getContent()));
        if (part.isMimeType("multipart/*") && part.getContent() instanceof Multipart multipart) {
            String html = "";
            for (int i = 0; i < multipart.getCount(); i++) {
                Part child = multipart.getBodyPart(i);
                if (Part.ATTACHMENT.equalsIgnoreCase(child.getDisposition())) continue;
                if (child.isMimeType("text/plain")) return text(child, depth + 1);
                String inner = text(child, depth + 1);
                if (html.isEmpty()) html = inner;
            }
            return html;
        }
        return "";
    }
}
