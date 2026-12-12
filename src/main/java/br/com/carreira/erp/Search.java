package br.com.carreira.erp;

import static br.com.carreira.erp.Store.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/search")
class Search {
    private static final int PAGE_SIZE = 20;
    private final Store store;

    Search(Store store) {
        this.store = store;
    }

    @GetMapping
    Map<String, Object> search(Principal principal, @RequestParam String q,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "Todos") String category) {
        Account a = store.account(principal.getName());
        a.require("ADMIN", "JURIDICO", "FINANCEIRO");
        String query = required(q, 120);
        if (query.length() < 2 || page < 0 || page > 500) throw bad("Informe ao menos dois caracteres e uma página válida.");
        choice(category, "Todos","Clientes","Processos","Documentos","Agenda","Oportunidades","Contratos");
        String pattern = "%" + query.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        String digits = query.replaceAll("[^0-9]", "");
        List<Map<String, Object>> results = store.rows("""
            with perm as (select cast(? as bigint) as uid, cast(? as boolean) as adm,
                              cast(? as boolean) as juridico, cast(? as boolean) as financeiro),
            results as (
                select 'Clientes' as category, c.id,c.name as label,c.email as description,'client-profile' as action
                from clients c,perm p where (p.adm or p.financeiro or c.owner_id=p.uid
                    or exists(select 1 from cases ca where ca.client_id=c.id and p.uid=any(array[ca.owner_id,ca.backup_id])))
                union all
                select 'Processos',c.id,c.title,concat_ws(' · ',nullif(c.cnj,''),u.name,pessoa.name),'open-case'
                from cases c join clients pessoa on pessoa.id=c.client_id join accounts u on u.id=c.owner_id,perm p
                where (p.adm or (p.juridico and p.uid=any(array[c.owner_id,c.backup_id])))
                union all
                select 'Documentos',d.case_id,d.name,c.title,'open-case'
                from documents d join cases c on c.id=d.case_id,perm p where (p.adm or (p.juridico and p.uid=any(array[c.owner_id,c.backup_id])))
                union all
                select 'Agenda',t.case_id,t.title,t.kind,'open-case'
                from tasks t join cases c on c.id=t.case_id,perm p where (p.adm or (p.juridico and p.uid=any(array[c.owner_id,c.backup_id])))
                union all
                select 'Oportunidades',l.id,l.name,l.email,'open-lead'
                from leads l,perm p where p.adm or (p.juridico and l.owner_id=p.uid)
                union all
                select 'Contratos',c.id,c.description,u.name,'search-contract'
                from contracts c join clients u on u.id=c.client_id,perm p where p.adm or p.financeiro
            )
            select * from results where (category=? or ?='Todos')
                and (sem_acento(label) like sem_acento(?) escape '!' or sem_acento(description) like sem_acento(?) escape '!'
                    or (? <> '' and regexp_replace(coalesce(description,''),'[^0-9]','','g') like ?))
            order by category,label,id limit ? offset ?
            """, a.id(),a.is("ADMIN"),a.is("JURIDICO"),a.is("FINANCEIRO"),category,category,pattern,pattern,
            digits.length() >= 5 ? digits : "", "%" + digits + "%",
            PAGE_SIZE + 1, page * PAGE_SIZE);
        return Map.of("items", results.stream().limit(PAGE_SIZE).toList(), "hasNext", results.size() > PAGE_SIZE);
    }
}
