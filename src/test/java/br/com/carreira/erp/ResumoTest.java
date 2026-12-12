package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ResumoTest extends ApiTest {
    @Autowired Mail mail;

    @Test
    void hojeVemPrimeiroEOsTotaisSaoReais() {  // F4
        User lawyer = newUser("JURIDICO");
        long caseId = newCase(newClient(lawyer.id()), lawyer.id(), null);
        LocalDate today = Notices.today();
        for (int i = 0; i < 500; i++) newTask(caseId, "Prazo", today.minusDays(1 + i % 60));
        newTask(caseId, "Audiência", today);
        long monitor = db.sql("insert into oab_monitors(account_id,oab_number,oab_uf) values(?,?,'SP') returning id")
            .params(lawyer.id(), String.valueOf(System.nanoTime() % 10_000_000)).query(Long.class).single();
        for (int i = 0; i < 45; i++) {
            db.sql("""
                insert into court_notices(djen_id,monitor_id,cnj,made_available_on,published_on,term_starts_on,source)
                values(?,?,?,?,?,?,'Servidor')""")
                .params(IntimacoesTest.DJEN.incrementAndGet(), monitor, cnj(), today.minusDays(i), today, today.plusDays(1)).update();
        }
        String text = mail.digest(lawyer.id(), false, "Advogada Teste");
        assertTrue(text.indexOf("HOJE (1)") < text.indexOf("ATRASADOS (500)"), "HOJE antes dos atrasados");
        assertTrue(text.contains("… e mais 470 no ERP"), "atrasados limitados");
        assertTrue(text.contains("AGUARDANDO ANÁLISE (45)"), "total real de intimações");
        assertTrue(text.contains("… e mais 15 no ERP"));
    }
}
