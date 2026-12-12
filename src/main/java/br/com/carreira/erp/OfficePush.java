package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications/push")
class OfficePush {
    private final Store store;
    private final ObjectMapper json;
    private final String contact;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
        .followRedirects(HttpClient.Redirect.NEVER).build();
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    OfficePush(Store store,ObjectMapper json,@Value("${ADMIN_EMAIL:}") String email) {
        this.store=store;
        this.json=json;
        contact="mailto:"+email;
    }

    static URI destination(String endpoint) {
        try {
            URI uri=URI.create(endpoint);
            String host=uri.getHost();
            if (host!=null && "https".equals(uri.getScheme()) && uri.getRawUserInfo()==null
                && uri.getPort()==-1 && uri.getFragment()==null && endpoint.length()<=2000
                && uri.getRawPath().length()>1 && (Set.of("fcm.googleapis.com","updates.push.services.mozilla.com",
                    "push.services.mozilla.com","web.push.apple.com").contains(host)
                    || host.endsWith(".notify.windows.com") || host.endsWith(".push.apple.com"))) return uri;
        } catch (IllegalArgumentException | NullPointerException ignored) {}
        throw bad("Serviço de notificações não reconhecido neste navegador.");
    }

    private long account(Principal principal) {
        Account a=store.account(principal.getName());
        a.require("ADMIN","FINANCEIRO","JURIDICO","CLIENTE");
        return a.id();
    }
    private boolean client(Principal principal) {
        return store.account(principal.getName()).is("CLIENTE");
    }

    @GetMapping
    Map<String,String> key(Principal principal) throws GeneralSecurityException {
        account(principal);
        if (store.rows("select public_key from office_push_keys").isEmpty()) {
            KeyPairGenerator generator=KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair pair=generator.generateKeyPair();
            var point=((ECPublicKey)pair.getPublic()).getW();
            byte[] raw=new byte[65];
            raw[0]=4;
            coordinate(raw,33,point.getAffineX().toByteArray());
            coordinate(raw,65,point.getAffineY().toByteArray());
            store.write("insert into office_push_keys(public_key,private_key) values (?,?) on conflict do nothing",
                B64.encodeToString(raw),pair.getPrivate().getEncoded());
        }
        return Map.of("key",store.sql("select public_key from office_push_keys").query(String.class).single());
    }

    private static void coordinate(byte[] raw,int end,byte[] number) {
        int n=Math.min(32,number.length);
        System.arraycopy(number,number.length-n,raw,end-n,n);
    }

    record Device(String endpoint,boolean enabled) {}
    @PutMapping
    void subscribe(Principal principal,@RequestBody Device device) {
        long id=account(principal);
        String endpoint=destination(device.endpoint()).toString();
        if (!device.enabled()) {
            store.write("delete from office_devices where endpoint=? and account_id=?",endpoint,id);
            return;
        }
        // Equipe acompanha a central de avisos; cliente acompanha os eventos do portal (andamentos, documentos, respostas, parcelas).
        String latest=client(principal) ? "(select coalesce(max(id),0) from client_events)" : "(select coalesce(max(id),0) from office_events)";
        store.write("insert into office_devices(endpoint,account_id,last_event) values (?,?," + latest + ")"
            + " on conflict(endpoint) do update set account_id=excluded.account_id,last_event=excluded.last_event,"
            + " next_attempt=now(), expires_at=excluded.expires_at", endpoint, id);
    }

    @PostMapping("/status")
    Map<String,Boolean> status(Principal principal,@RequestBody Device device) {
        return Map.of("active",!store.rows("select 1 from office_devices where endpoint=? and account_id=? and expires_at>now()",
            device.endpoint(),account(principal)).isEmpty());
    }

    // Web Push sem conteúdo. Nem o provedor nem a tela bloqueada recebem informações do escritório.
    String authorization(URI endpoint,Map<String,Object> keys) throws Exception {
        String header=B64.encodeToString("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
        String payload=B64.encodeToString(json.writeValueAsBytes(Map.of("aud","https://"+endpoint.getHost(),
            "sub",contact,"exp",Instant.now().plusSeconds(3600).getEpochSecond())));
        String unsigned=header+"."+payload;
        Signature signature=Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initSign(KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec((byte[])keys.get("private_key"))));
        signature.update(unsigned.getBytes(StandardCharsets.US_ASCII));
        return "vapid t="+unsigned+"."+B64.encodeToString(signature.sign())+", k="+keys.get("public_key");
    }

    private final java.util.concurrent.atomic.AtomicBoolean running=new java.util.concurrent.atomic.AtomicBoolean();

    @Scheduled(fixedDelay=15000,initialDelay=20000)
    void dispatch() {
        if (!running.compareAndSet(false,true)) return;
        Thread.startVirtualThread(() -> {
            try { sendPending(); }
            catch (RuntimeException ex) { warn(); }
            finally { running.set(false); }
        });
    }

    private void sendPending() {
        store.write("delete from office_devices where expires_at<=now()");
        var devices=store.rows("""
            select d.endpoint,d.account_id,x.latest from office_devices d join accounts ac on ac.id=d.account_id and ac.enabled
            cross join lateral (select case when ac.role='CLIENTE' then
                (select max(e.id) from client_events e left join cases c on c.id=e.case_id where e.client_id=ac.client_id
                  and e.id>d.last_event and e.created_at>now()-interval '24 hours' and (e.case_id is null or c.shared))
              else (select max(id) from office_visible v where v.account_id=d.account_id
                and v.read_at is null and v.id>d.last_event and v.created_at>now()-interval '24 hours') end as latest) x
            where d.next_attempt<=now() and x.latest is not null order by d.next_attempt limit 25
            """);
        if (devices.isEmpty()) return;
        var keys=store.row("select * from office_push_keys");
        for (var d:devices) {
            String endpoint=(String)d.get("endpoint");
            Object account=d.get("account_id");
            if (store.write("update office_devices set next_attempt=now()+interval '5 minutes' where endpoint=? and account_id=? and next_attempt<=now()",endpoint,account)==0) continue;
            try {
                URI target=destination(endpoint);
                var request=HttpRequest.newBuilder(target).timeout(Duration.ofSeconds(5))
                    .header("TTL","1800").header("Authorization",authorization(target,keys))
                    .POST(HttpRequest.BodyPublishers.noBody()).build();
                int status=http.send(request,HttpResponse.BodyHandlers.discarding()).statusCode();
                if (status==404 || status==410) store.write("delete from office_devices where endpoint=? and account_id=?",endpoint,account);
                else if (status/100==2) store.write("update office_devices set last_event=?,next_attempt=now() where endpoint=? and account_id=?",d.get("latest"),endpoint,account);
                else warn();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) { warn(); }
        }
    }

    /** Uma vez por parcela: aviso ao cliente quando faltam até 3 dias para o vencimento (só contratos ativos e liberados no portal). */
    @Scheduled(cron="0 0 9 * * *", zone="America/Sao_Paulo")
    void dueReminders() {
        store.write("""
            insert into client_events(client_id,kind,ref_id)
            select b.client_id,'parcela',b.id from invoice_balances b join contracts c on c.id=b.contract_id
            where c.portal_visible and c.status='Ativo' and b.amount>b.paid
              and b.due_on between current_date and current_date+3
            on conflict (kind,ref_id) do nothing
            """);
    }

    private void warn() {
        System.getLogger("office.push").log(System.Logger.Level.WARNING,"Falha ao entregar aviso push. Nova tentativa em cinco minutos.");
    }
}
