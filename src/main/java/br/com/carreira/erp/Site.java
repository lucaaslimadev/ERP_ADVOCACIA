package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class Site {
    private final Store store;
    private final String token;
    private final EventQueue events;

    Site(Store store, EventQueue events, @Value("${SITE_TOKEN:}") String token) {
        this.store = store;
        this.token = token;
        this.events = events;
    }

    record Lead(String externalId, String name, String email, String phone, String source, String area, String message,
                String requestedService, Boolean consent) {}

    @PostMapping("/site/leads")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Transactional
    void submitLead(@RequestHeader(value = "X-Site-Token", defaultValue = "") String supplied, @RequestBody Lead input) {
        if (token.length() < 32 || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Integração indisponível.");
        }
        String service = input.requestedService() == null ? "Contato" :
            choice(input.requestedService(), "Contato", "Atendimento", "Agendamento");
        store.sql("""
            insert into leads(external_id,name,email,phone,source,area,message,requested_service,consent_at)
            values(?,?,?,?,?,?,?,?,case when ? then now() end)
            on conflict(external_id) do nothing returning id
            """, required(input.externalId(), 150), required(input.name(), 160), email(input.email()),
            optional(input.phone(), 40), required(input.source(), 80), optional(input.area(), 80),
            optional(input.message(), 5000), service, Boolean.TRUE.equals(input.consent()))
            .query(Long.class).optional().ifPresent(id -> {
                store.audit(null, "Interessado recebido do site", "Interessado", id);
                events.publish("CONTATO_RECEBIDO", id);
            });
    }

    @GetMapping("/editorial/articles")
    List<Map<String, Object>> articles(Principal principal) {
        store.account(principal.getName()).require("ADMIN", "EDITOR");
        return store.rows("select * from articles order by updated_at desc");
    }

    record Article(String title, String slug, String summary, String body, boolean published) {}

    @PostMapping("/editorial/articles")
    @Transactional
    void create(Principal principal, @RequestBody Article input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "EDITOR");
        long id = store.insert("""
            insert into articles(title,slug,summary,body,published_at) values(?,?,?,?,case when ? then now() end)
            """, required(input.title(), 180), slug(input.slug()), required(input.summary(), 500),
            required(input.body(), 30000), input.published());
        store.audit(a, input.published() ? "Artigo publicado" : "Rascunho criado", "Artigo", id);
    }

    @PutMapping("/editorial/articles/{id}")
    @Transactional
    void edit(Principal principal, @PathVariable long id, @RequestBody Article input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "EDITOR");
        store.row("select id from articles where id=?", id);
        store.write("""
            update articles set title=?,slug=?,summary=?,body=?,published_at=case when ? then coalesce(published_at,now()) end,
                                updated_at=now() where id=?
            """, required(input.title(), 180), slug(input.slug()), required(input.summary(), 500),
            required(input.body(), 30000), input.published(), id);
        store.audit(a, input.published() ? "Artigo publicado" : "Rascunho salvo", "Artigo", id);
    }

    record Content(String title, String introduction, String presentation, String contactEmail, String openingHours) {}

    @GetMapping("/public/site")
    Map<String, Object> publicContent() {
        return store.row("""
            select title,introduction,presentation,contact_email,opening_hours from site_content where id=1
            """);
    }

    @PutMapping("/editorial/site")
    @Transactional
    void siteContent(Principal principal, @RequestBody Content input) {
        Account a = store.account(principal.getName());
        a.require("ADMIN","EDITOR");
        String contactEmail = optional(input.contactEmail(),254);
        store.write("""
            update site_content set title=?,introduction=?,presentation=?,contact_email=?,opening_hours=?,updated_at=now()
            where id=1
            """, optional(input.title(),160), optional(input.introduction(),500), optional(input.presentation(),4000),
            contactEmail.isEmpty() ? "" : email(contactEmail),optional(input.openingHours(),160));
        store.audit(a,"Conteúdo institucional atualizado","Site",1);
    }

    @GetMapping("/public/articles")
    List<Map<String, Object>> feed() {
        return store.rows("""
            select title,slug,summary,published_at from articles where published_at is not null order by published_at desc limit 100
            """);
    }

    @GetMapping("/public/articles/{slug}")
    Map<String, Object> article(@PathVariable String slug) {
        return store.row("select title,slug,summary,body,published_at from articles where slug=? and published_at is not null", slug);
    }

    private String slug(String value) {
        String text = required(value, 100);
        if (!text.matches("[a-z0-9]+(-[a-z0-9]+)*")) throw bad("Use letras minúsculas, números e hífens no endereço.");
        return text;
    }
}
