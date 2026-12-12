package br.com.carreira.erp;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Falhas e atrasos das integrações (DJEN, DataJud, IMAP e SMTP), para o painel e o resumo diário. Antes, uma
 * integração parada só aparecia num log que ninguém lia, e prazos deixavam de chegar em silêncio (auditoria A-06, D6, D8).
 */
@Component
class Alerts {
    /** Sem busca de intimações há mais que isso, a OAB entra no alerta (o DJEN é consultado 3 vezes ao dia). */
    static final int DJEN_STALE_HOURS = 26;
    static final int DATAJUD_STALE_HOURS = 36;
    static final int IMAP_STALE_HOURS = 3;

    private final Store store;
    private final boolean imap;
    private final boolean datajud;

    Alerts(Store store, @Value("${MAIL_IMAP_HOST:}") String imapHost, @Value("${DATAJUD_AGENDADO:true}") boolean datajud) {
        this.store = store;
        this.imap = !imapHost.isBlank();
        this.datajud = datajud;
    }

    /** Alertas que a pessoa deve ver: o ADMIN vê todos; o jurídico, os das próprias OABs e processos e os de e-mail. */
    List<String> forAccount(long accountId, boolean admin) {
        List<String> alerts = new ArrayList<>();
        for (Map<String, Object> m : store.rows("""
                select m.oab_number, m.oab_uf, m.last_error, m.last_sync_at, a.name,
                       coalesce(m.last_sync_at < now() - make_interval(hours => ?), m.created_at < now() - make_interval(hours => ?)) as stale
                from oab_monitors m join accounts a on a.id=m.account_id
                where m.active and (? or m.account_id=?) order by a.name
                """, DJEN_STALE_HOURS, DJEN_STALE_HOURS, admin, accountId)) {
            String oab = "OAB " + m.get("oab_number") + "/" + m.get("oab_uf") + " (" + m.get("name") + ")";
            if (m.get("last_error") != null) alerts.add("Intimações do DJEN: a última busca da " + oab + " falhou: " + m.get("last_error"));
            else if (Boolean.TRUE.equals(m.get("stale"))) {
                alerts.add("Intimações do DJEN: a " + oab + " está sem busca há mais de " + DJEN_STALE_HOURS
                    + " horas. Abra a tela de Intimações e clique em Buscar agora.");
            }
        }
        if (datajud) {
            Map<String, Object> d = store.row("""
                select count(*) filter (where datajud_error is not null and datajud_checked_at > now() - make_interval(hours => ?)) as failed,
                       max(datajud_error) filter (where datajud_error is not null and datajud_checked_at > now() - make_interval(hours => ?)) as example,
                       count(*) as total, max(datajud_checked_at) > now() - make_interval(hours => ?) as recent
                from cases where cnj<>'' and status<>'Encerrado' and (? or ?=any(array[owner_id,backup_id]))
                """, DATAJUD_STALE_HOURS, DATAJUD_STALE_HOURS, DATAJUD_STALE_HOURS, admin, accountId);
            long failed = ((Number) d.get("failed")).longValue(), total = ((Number) d.get("total")).longValue();
            if (failed > 0) alerts.add("Movimentações do DataJud: " + failed + " processo(s) sem retorno na última consulta ("
                + d.get("example") + ").");
            else if (admin && total > 0 && !Boolean.TRUE.equals(d.get("recent"))) {
                alerts.add("Movimentações do DataJud: nenhuma consulta nas últimas " + DATAJUD_STALE_HOURS + " horas.");
            }
        }
        if (imap) {
            Map<String, Object> box = store.row("""
                select last_error, coalesce(last_check_at < now() - make_interval(hours => ?), true) as stale from mailbox_state where id=1
                """, IMAP_STALE_HOURS);
            if (box.get("last_error") != null) alerts.add("E-mails dos tribunais (IMAP): a leitura da caixa falhou: " + box.get("last_error"));
            else if (Boolean.TRUE.equals(box.get("stale"))) alerts.add("E-mails dos tribunais (IMAP): a caixa não é lida há mais de "
                + IMAP_STALE_HOURS + " horas.");
        }
        Map<String, Object> out = store.row("""
            select count(*) as failed, max(last_error) as example from mail_outbox
            where sent_at is null and last_error is not null and created_at > now() - interval '3 days'
            """);
        if (((Number) out.get("failed")).longValue() > 0) {
            alerts.add("Envio de e-mails (SMTP): " + out.get("failed") + " e-mail(s) não enviado(s) nos últimos 3 dias ("
                + out.get("example") + "). Avisos de prazo e o resumo diário podem não ter chegado.");
        }
        return alerts;
    }
}
