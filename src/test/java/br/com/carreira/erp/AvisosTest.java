package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;

class AvisosTest extends ApiTest {
    @Test
    void carteiraLeituraHistoricoEConflito() throws Exception {
        User owner = newUser("JURIDICO"), deputy = newUser("JURIDICO"), other = newUser("JURIDICO");
        long id = newCase(newClient(owner.id()),owner.id(),null);
        String path = "/api/cases/"+id, inbox="/api/notifications";
        read(owner,"PUT",path+"/substituto",Map.of("backupId",deputy.id(),"revision",0));
        var item = read(deputy,"GET",inbox,null).get("items").get(0);
        assertEquals(id,item.get("case_id").asLong());
        assertTrue(item.get("actor").isTextual());
        assertEquals(0,read(other,"GET",inbox,null).get("items").size());
        assertEquals(404,status(other,"GET",inbox+"/history/"+id,null));
        assertEquals(403,status(newUser("CLIENTE"),"GET",inbox,null));
        read(other,"PUT",inbox+"/read",Map.of("id",item.get("id").asLong()));
        assertEquals(1,read(deputy,"GET",inbox+"/summary",null).get("unread").asInt());
        read(deputy,"PUT",inbox+"/read",Map.of("id",item.get("id").asLong()));
        assertEquals(0,read(deputy,"GET",inbox+"/summary",null).get("unread").asInt());
        var body = Map.of("title","Título novo","area","Civil","status","Em andamento","revision",1);
        read(owner,"PUT",path,body);
        assertEquals(409,status(deputy,"PUT",path,body));
        assertTrue(read(owner,"GET",inbox+"/history/"+id,null).get("items").get(0).get("changes").asText().contains("Título novo"));
        read(owner,"PUT",path+"/substituto",Map.of("revision",2));
        assertEquals(0,read(deputy,"GET",inbox,null).get("items").size());
    }

    @Test
    void preferenciasERevisaoDePrazos() throws Exception {
        User owner = newUser("JURIDICO");
        long id = newCase(newClient(owner.id()),owner.id(),null);
        String inbox="/api/notifications";
        read(owner,"PUT",inbox+"/preferences",List.of("agenda"));
        int initial=read(owner,"GET",inbox,null).get("items").size();
        long task = newTask(id,"Prazo",LocalDate.now());
        assertEquals(initial,read(owner,"GET",inbox,null).get("items").size());
        read(owner,"PUT",inbox+"/preferences",List.of());
        var body=Map.of("revision",0,"title","Revisar","kind","Prazo","dueOn",LocalDate.now().plusDays(2).toString());
        read(admin(),"PUT","/api/tasks/"+task,body);
        assertEquals(409,status(owner,"PUT","/api/tasks/"+task,body));
        assertEquals(409,status(owner,"PUT","/api/tasks/"+task+"/complete?revision=0",null));
        var item=read(owner,"GET",inbox,null).get("items").get(0);
        assertTrue(item.get("changes").asText().contains("due_on"));
        read(owner,"PUT",inbox+"/read",Map.of("id",item.get("id").asLong(),"all",true));
        assertEquals(0,read(owner,"GET",inbox+"?unread=true",null).get("items").size());
    }

    @Test
    void pushRequerContaInternaEDestinoAceito() throws Exception {
        String push="/api/notifications/push";
        // Cliente do portal também recebe avisos (sem conteúdo); só o editorial fica de fora.
        assertEquals(403,status(newUser("EDITOR"),"GET",push,null));
        assertEquals(200,status(newUser("CLIENTE"),"GET",push,null));
        var pub=read(admin(),"GET",push,null).get("key").asText();
        assertEquals(65,Base64.getUrlDecoder().decode(pub).length);
        assertEquals(pub,read(admin(),"GET",push,null).get("key").asText());
        assertEquals(400,status(admin(),"PUT",push,Map.of("endpoint","https://example.invalid/test","enabled",true)));
    }

    @Test
    void eventoDoClienteSoQuandoCompartilhado() {
        User owner=newUser("JURIDICO");
        long client=newClient(owner.id());
        long id=newCase(client,owner.id(),null);
        String count="select count(*) from client_events where client_id=? and kind='andamento'";
        long update=db.sql("insert into updates(case_id,description) values (?,'interno') returning id").params(id).query(Long.class).single();
        assertEquals(0,db.sql(count).params(client).query(Integer.class).single());
        db.sql("update updates set shared=true where id=?").params(update).update();
        db.sql("update updates set shared=false where id=?").params(update).update();
        db.sql("update updates set shared=true where id=?").params(update).update();
        assertEquals(1,db.sql(count).params(client).query(Integer.class).single());
    }

    @org.springframework.beans.factory.annotation.Autowired OfficeNotifications notifications;

    @Test
    void lembreteDoDiaSemRepeticao() throws Exception {
        User owner=newUser("JURIDICO");
        long id=newCase(newClient(owner.id()),owner.id(),null);
        long task=newTask(id,"Prazo",Notices.today());
        notifications.remind();
        notifications.remind();
        String query="select count(*) from office_events e join office_inbox i on i.event_id=e.id where e.task_id=? and i.account_id=? and i.read_at is null";
        assertEquals(1,db.sql(query).params(task,owner.id()).query(Integer.class).single());
        read(owner,"PUT","/api/tasks/"+task+"/complete",null);
        assertEquals(0,db.sql(query).params(task,owner.id()).query(Integer.class).single());
    }
}
