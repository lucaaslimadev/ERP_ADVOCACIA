package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BaseApiTest extends ApiTest {
    @Test
    void juridicoEntraEFinanceiroNaoVeProcessos() throws Exception {
        User legal = newUser("JURIDICO");
        long client = newClient(legal.id());
        long caseId = newCase(client, legal.id(), null);
        assertEquals(200, status(legal, "GET", "/api/cases/" + caseId, null));
        assertEquals(403, status(newUser("FINANCEIRO"), "GET", "/api/cases/" + caseId, null));
        assertEquals(401, status(null, "GET", "/api/work", null));
    }
}
