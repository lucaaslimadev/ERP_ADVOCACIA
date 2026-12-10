package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.MimeMessage;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

class MailTest {
    @RegisterExtension
    static GreenMailExtension mailServer = new GreenMailExtension(ServerSetupTest.SMTP_IMAP);

    @Test
    void validaDigitoVerificadorCnj() {
        assertTrue(Inbox.validCnj("15010687320248260161"));
        assertTrue(Inbox.validCnj("00010138320268260079"));
        assertFalse(Inbox.validCnj("15010687420248260161"));
        assertEquals(Set.of("1501068-73.2024.8.26.0161", "0001013-83.2026.8.26.0079"),
            Inbox.cnjs("Processo 1501068-73.2024.8.26.0161 e 00010138320268260079; telefone 14 99999-1234; inválido 1501068-74.2024.8.26.0161"));
    }

    @Test
    void leCaixaSemAlterarEIgnoraProprioRemetenteEEmailsSemProcesso() throws Exception {
        mailServer.setUser("escritorio@teste.local", "escritorio@teste.local", "senha");
        GreenMailUtil.sendTextEmail("escritorio@teste.local", "push@tjsp.jus.br", "Intimação - Processo 1501068-73.2024.8.26.0161",
            "Foi disponibilizada intimação no processo 1501068-73.2024.8.26.0161.", ServerSetupTest.SMTP);
        GreenMailUtil.sendTextEmail("escritorio@teste.local", "amigo@teste.local", "Almoço", "Sem processo aqui.", ServerSetupTest.SMTP);
        GreenMailUtil.sendTextEmail("escritorio@teste.local", "erp@teste.local", "Resumo 1501068-73.2024.8.26.0161",
            "Mensagem do próprio ERP.", ServerSetupTest.SMTP);
        var settings = new Inbox.Settings("127.0.0.1", ServerSetupTest.IMAP.getPort(), false, "escritorio@teste.local", "senha", "INBOX");

        Inbox.Batch first = Inbox.fetch(settings, null, null, "erp@teste.local", 300);
        assertEquals(1, first.messages().size());
        var message = first.messages().getFirst();
        assertEquals(Set.of("1501068-73.2024.8.26.0161"), message.cnjs());
        assertTrue(message.sender().contains("push@tjsp.jus.br"));
        assertTrue(message.subject().startsWith("Intimação"));
        assertEquals(3, first.lastUid());

        GreenMailUtil.sendTextEmail("escritorio@teste.local", "push@trt15.jus.br", "Movimentação",
            "Processo 0001013-83.2026.8.26.0079 teve audiência designada.", ServerSetupTest.SMTP);
        Inbox.Batch second = Inbox.fetch(settings, first.uidValidity(), first.lastUid(), "erp@teste.local", 300);
        assertEquals(1, second.messages().size(), "só a mensagem nova é lida");
        assertEquals(4, second.lastUid());
        Inbox.Batch third = Inbox.fetch(settings, second.uidValidity(), second.lastUid(), "erp@teste.local", 300);
        assertTrue(third.messages().isEmpty(), "nada é relido");
        assertEquals(4, mailServer.getReceivedMessages().length, "a caixa não é alterada");
    }

    @Test
    void enviaPorSmtp() throws Exception {
        Mail mail = new Mail(null, "127.0.0.1", ServerSetupTest.SMTP.getPort(), "nenhuma", "", "", "erp@teste.local",
            "Danilo Carreira Advogados", "http://localhost:4185/rp-juridico");
        assertTrue(mail.configured());
        mail.sendNow("advogado@teste.local", "Resumo do escritório", "Prazo amanhã: Contestação.");
        MimeMessage[] received = mailServer.getReceivedMessages();
        assertEquals(1, received.length);
        assertEquals("Resumo do escritório", received[0].getSubject());
        assertTrue(GreenMailUtil.getBody(received[0]).contains("Contesta"));
    }

    @Test
    void calculaPrazosNoCalendarioForense() {
        var calendar = new Deadlines.Calendar(new HashSet<>(Set.of(LocalDate.of(2026, 12, 8))));
        var term = calendar.term(LocalDate.of(2026, 12, 4));
        assertEquals(LocalDate.of(2026, 12, 7), term.publishedOn());
        assertEquals(LocalDate.of(2026, 12, 9), term.startsOn(), "pula o feriado de 8/12");
        assertEquals(LocalDate.of(2027, 1, 29), calendar.deadline(term.startsOn(), 15, true), "suspende no recesso");
        assertEquals(LocalDate.of(2026, 4, 3), Deadlines.easter(2026).minusDays(2), "Sexta-feira Santa 2026");
        assertFalse(calendar.businessDay(LocalDate.of(2026, 2, 16)), "Carnaval 2026");
        assertEquals(LocalDate.of(2026, 11, 23), calendar.deadline(LocalDate.of(2026, 11, 9), 14, false),
            "corridos: 22/11 é domingo, prorroga para segunda");
    }

    @Test
    void identificaTribunalPeloNumeroCnj() {
        assertEquals("tjsp", Datajud.alias("1501068-73.2024.8.26.0161"));
        assertEquals("trt15", Datajud.alias("0010000-00.2025.5.15.0025"));
        assertEquals("trf3", Datajud.alias("5000000-00.2025.4.03.6100"));
        assertEquals("tjdft", Datajud.alias("0700000-00.2025.8.07.0001"));
        assertEquals("tst", Datajud.alias("1000000-00.2025.5.00.0000"));
        assertNull(Datajud.alias("123"));
    }
}
