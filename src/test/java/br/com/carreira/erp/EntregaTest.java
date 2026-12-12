package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class EntregaTest extends ApiTest {
    @Test
    void chaveDataJud() {
        assertFalse(Datajud.resolveKey("").isBlank());
        assertEquals(Datajud.resolveKey(null), Datajud.resolveKey("  "));
        assertEquals("APIKey teste", Datajud.resolveKey(" APIKey teste "));
    }

    @Test
    void paginaInvalidaNaoEncerraBusca() throws Exception {
        assertEquals(0, Notices.pageCount(json.readTree("{\"items\":[],\"count\":0}"), -1));
        for (String value : new String[]{"{}", "{\"items\":[]}", "{\"items\":null,\"count\":0}",
                "{\"items\":[],\"count\":-1}", "{\"items\":[],\"count\":11}"}) {
            assertThrows(IllegalStateException.class, () -> Notices.pageCount(json.readTree(value), 10));
        }
    }

    @Test
    void paginacaoMantemCarteirasSeparadas() throws Exception {
        User user = newUser("JURIDICO");
        long client = newClient(user.id());
        for (int i = 0; i < 53; i++) newCase(client,user.id(),null);
        User other = newUser("JURIDICO");
        newCase(newClient(other.id()),other.id(),null);
        var first = read(user,"GET","/api/work?view=cases",null).get("cases");
        var second = read(user,"GET","/api/work?view=cases&page=2",null).get("cases");
        assertEquals(50, first.size());
        assertEquals(3, second.size());
        assertNotEquals(first.get(49).get("id"), second.get(0).get("id"));
        String title = second.get(2).get("title").asText();
        assertEquals(1,read(user,"GET","/api/work?view=cases&q="+title.split("-")[1],null).get("cases").size());
        assertEquals(53,read(user,"GET","/api/work/options",null).get("cases").size());
        assertEquals(0,read(newUser("FINANCEIRO"),"GET","/api/work/options",null).get("cases").size());
        assertEquals(403,status(newUser("CLIENTE"),"GET","/api/work/options",null));
    }

    @Test
    void painelTemTotaisEAgendaTemIntervalo() throws Exception {
        User user = newUser("JURIDICO");
        long id = newCase(newClient(user.id()),user.id(),null);
        LocalDate start = LocalDate.of(2027,1,1);
        for (int i = 0; i < 8; i++) newTask(id,"Prazo",start.plusDays(i));
        newTask(id,"Prazo",start.plusDays(42));
        var home = read(user,"GET","/api/work",null);
        assertEquals(9,home.get("openTasks").asInt());
        assertEquals(6,home.get("tasks").size());
        assertEquals(0,home.get("cases").size());
        assertEquals(8,read(user,"GET","/api/work?view=agenda&start="+start,null).get("tasks").size());
    }
}
