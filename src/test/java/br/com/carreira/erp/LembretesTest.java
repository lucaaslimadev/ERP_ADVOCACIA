package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

class LembretesTest extends ApiTest {
    @Autowired WhatsApp whatsapp;

    @DynamicPropertySource
    static void whatsapp(DynamicPropertyRegistry registry) {
        registry.add("WHATSAPP_TOKEN", () -> "token-falso");
        registry.add("WHATSAPP_PHONE_ID", () -> "123");
        registry.add("WHATSAPP_URL", () -> "http://127.0.0.1:9/v21.0");
    }

    long reminders(long client) {
        return db.sql("select count(*) from whatsapp_outbox where client_id=?").param(client).query(Long.class).single();
    }

    @Test
    void lembreteDeParcelaPerdidoSaiNaExecucaoSeguinteUmaVezSo() {  // F8
        User lawyer = newUser("JURIDICO");
        long client = newClient(lawyer.id());
        db.sql("update clients set phone='14999998888', whatsapp_optin=true where id=?").param(client).update();
        long contract = db.sql("insert into contracts(client_id,description,total,status) values(?,'Honorários',900,'Ativo') returning id")
            .param(client).query(Long.class).single();
        // o lembrete de "3 dias antes" deveria ter saído ontem; o app estava fora
        db.sql("insert into invoices(contract_id,installment,amount,due_on) values(?,1,300,?)").params(contract, Notices.today().plusDays(2)).update();
        whatsapp.reminders();
        assertEquals(1, reminders(client));
        whatsapp.reminders();
        assertEquals(1, reminders(client), "não repete na hora seguinte");
        db.sql("update invoices set due_on=? where contract_id=?").params(Notices.today(), contract).update();
        whatsapp.reminders();
        assertEquals(2, reminders(client), "no dia do vencimento sai o segundo lembrete");
    }

    @Test
    void lembreteDeAudienciaDeAmanha() {
        User lawyer = newUser("JURIDICO");
        long client = newClient(lawyer.id());
        db.sql("update clients set phone='14999997777', whatsapp_optin=true where id=?").param(client).update();
        newTask(newCase(client, lawyer.id(), null), "Audiência", Notices.today().plusDays(1));
        whatsapp.reminders();
        whatsapp.reminders();
        assertEquals(1, reminders(client));
    }
}
