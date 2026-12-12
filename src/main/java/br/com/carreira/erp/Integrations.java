package br.com.carreira.erp;

import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Situação das integrações externas, para a interface mostrar ou esconder as ações. */
@RestController
class Integrations {
    private final Store store;
    private final Billing billing;
    private final ESign esign;
    private final WhatsApp whatsapp;
    private final Mail mail;

    Integrations(Store store, Billing billing, ESign esign, WhatsApp whatsapp, Mail mail) {
        this.store = store;
        this.billing = billing;
        this.esign = esign;
        this.whatsapp = whatsapp;
        this.mail = mail;
    }

    @GetMapping("/api/integracoes")
    Map<String, Object> status(Principal principal) {
        store.account(principal.getName()).require("ADMIN", "JURIDICO", "FINANCEIRO");
        return Map.of("asaas", billing.status(), "zapsign", esign.status(), "whatsapp", whatsapp.status(),
            "email", Map.of("configured", mail.configured()));
    }
}
