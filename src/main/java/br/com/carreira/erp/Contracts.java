package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.Principal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/contracts")
class Contracts {
    private final Store store;

    Contracts(Store store) {
        this.store = store;
    }

    record Draft(long clientId, Long caseId, String description, BigDecimal total, int installments, LocalDate firstDue) {}

    @PostMapping
    @Transactional
    Map<String, Long> draft(Principal principal, @RequestBody Draft input) {
        Account a = staff(principal);
        BigDecimal total = money(input.total());
        if (input.installments() < 1 || input.installments() > 60 || input.firstDue() == null) {
            throw bad("Informe o primeiro vencimento e de 1 a 60 parcelas.");
        }
        if (input.caseId() != null) store.row("select id from cases where id=? and client_id=?", input.caseId(), input.clientId());
        regular(total,input.installments());
        long id = store.insert("""
            insert into contracts(client_id,case_id,description,total,first_due,installment_count) values(?,?,?,?,?,?)
            """, input.clientId(), input.caseId(), required(input.description(), 180), total, input.firstDue(), input.installments());
        store.audit(a, "Rascunho de contrato criado", "Contrato", id);
        return Map.of("id",id);
    }

    @PutMapping("/{id}/send")
    @Transactional
    void awaitingSignature(Principal principal, @PathVariable long id) {
        Account a = staff(principal);
        if (store.write("update contracts set status='Aguardando assinatura' where id=? and status='Rascunho'", id) != 1) {
            throw bad("Somente rascunhos podem aguardar assinatura.");
        }
        store.audit(a,"Contrato marcado para assinatura externa","Contrato",id);
    }

    record Signature(LocalDate signedOn, String reference) {}

    @PutMapping("/{id}/signature")
    @Transactional
    void signature(Principal principal, @PathVariable long id, @RequestBody Signature input) {
        Account a = staff(principal);
        if (input.signedOn() == null || input.signedOn().isAfter(LocalDate.now(ZoneId.of("America/Sao_Paulo")))) {
            throw bad("Informe a data em que ocorreu a assinatura externa.");
        }
        if (store.write("""
            update contracts set status='Assinado',signed_on=?,signature_reference=?
            where id=? and status='Aguardando assinatura'
            """, input.signedOn(),required(input.reference(),300),id) != 1) {
            throw bad("O contrato precisa aguardar assinatura.");
        }
        store.audit(a,"Assinatura externa registrada","Contrato",id);
    }

    @PutMapping("/{id}/activate")
    @Transactional
    void activate(Principal principal, @PathVariable long id) {
        Account a = staff(principal);
        a.require("ADMIN");
        var current = store.row("select status,total,first_due,installment_count from contracts where id=? for update", id);
        if ("Ativo".equals(current.get("status"))) return;
        if (!"Assinado".equals(current.get("status"))) throw bad("Registre a assinatura externa antes da ativação.");
        BigDecimal total = (BigDecimal) current.get("total");
        int installments = (Integer) current.get("installment_count");
        LocalDate firstDue = ((java.sql.Date) current.get("first_due")).toLocalDate();
        BigDecimal regular = regular(total, installments);
        for (int index = 0; index < installments; index++) {
            BigDecimal value = index == installments - 1 ? total.subtract(regular.multiply(BigDecimal.valueOf(index))) : regular;
            store.write("insert into invoices(contract_id,installment,amount,due_on) values(?,?,?,?)",
                id,index+1,value,firstDue.plusMonths(index));
        }
        store.write("update contracts set status='Ativo',activated_by=?,activated_at=now() where id=?",a.id(),id);
        store.audit(a,"Contrato ativado e parcelas geradas","Contrato",id);
    }

    record Publication(boolean visible) {}

    @PutMapping("/{id}/publication")
    @Transactional
    void publication(Principal principal, @PathVariable long id, @RequestBody Publication input) {
        Account a = staff(principal);
        a.require("ADMIN");
        if (store.write("update contracts set portal_visible=? where id=? and status='Ativo'", input.visible(), id) != 1) {
            throw bad("Somente contratos ativos podem ser compartilhados.");
        }
        store.audit(a,input.visible() ? "Contrato publicado no portal" : "Contrato retirado do portal","Contrato",id);
    }

    private BigDecimal regular(BigDecimal total, int installments) {
        BigDecimal value = total.divide(BigDecimal.valueOf(installments), 2, RoundingMode.DOWN);
        if (value.signum() <= 0) throw bad("O valor deve permitir parcelas de pelo menos um centavo.");
        return value;
    }

    private Account staff(Principal principal) {
        Account a = store.account(principal.getName());
        a.require("ADMIN","FINANCEIRO");
        return a;
    }
}
