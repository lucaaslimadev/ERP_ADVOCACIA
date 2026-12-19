package br.com.carreira.erp;

import java.time.LocalDate;
import java.util.Set;

/** Harness de auditoria: chama Deadlines.Calendar real (target/classes) e compara com o esperado pelo CPC. */
public class PrazoHarness {
    static int fail = 0;
    static Deadlines.Calendar cal = new Deadlines.Calendar(Set.of());

    static void caso(String nome, String disp, int dias, boolean uteis, String pubEsp, String iniEsp, String fimEsp) {
        LocalDate d = LocalDate.parse(disp);
        Deadlines.Term t = cal.term(d);
        LocalDate fim = cal.deadline(t.startsOn(), dias, uteis);
        boolean ok = t.publishedOn().toString().equals(pubEsp) && t.startsOn().toString().equals(iniEsp) && fim.toString().equals(fimEsp);
        if (!ok) fail++;
        System.out.printf("%-4s %-55s disp=%s pub=%s(esp %s) inicio=%s(esp %s) fim=%s(esp %s)%n", ok ? "OK" : "DIF", nome, d,
            t.publishedOn(), pubEsp, t.startsOn(), iniEsp, fim, fimEsp);
    }

    public static void main(String[] a) {
        System.out.println("Pascoa 2026=" + Deadlines.easter(2026) + " 2027=" + Deadlines.easter(2027) + " 2028=" + Deadlines.easter(2028));
        caso("Sexta antes do recesso, 15 uteis", "2026-12-11", 15, true, "2026-12-14", "2026-12-15", "2027-02-04");
        caso("Inicio cai no recesso + Carnaval no meio", "2026-12-17", 15, true, "2026-12-18", "2027-01-21", "2027-02-12");
        caso("Disponibilizada durante o recesso, 5 uteis", "2027-01-05", 5, true, "2027-01-21", "2027-01-22", "2027-01-28");
        caso("Vespera Sexta Santa + Tiradentes, 15 uteis", "2026-04-01", 15, true, "2026-04-02", "2026-04-06", "2026-04-27");
        caso("Vespera Consciencia Negra 20/11, 5 uteis", "2026-11-18", 5, true, "2026-11-19", "2026-11-23", "2026-11-27");
        caso("Vespera Corpus Christi, 5 uteis", "2026-06-02", 5, true, "2026-06-03", "2026-06-05", "2026-06-11");
        caso("Sexta antes do Carnaval, 5 uteis", "2026-02-13", 5, true, "2026-02-18", "2026-02-19", "2026-02-25");
        caso("Virada de ano 2027->2028 (recesso)", "2027-12-17", 5, true, "2028-01-21", "2028-01-24", "2028-01-28");
        caso("Finados segunda 02/11/2026, 5 uteis", "2026-10-30", 5, true, "2026-11-03", "2026-11-04", "2026-11-10");
        caso("Sabado disponibilizacao, 1 util", "2026-03-07", 1, true, "2026-03-09", "2026-03-10", "2026-03-10");
        caso("Corridos 30 dias", "2026-10-29", 30, false, "2026-10-30", "2026-11-03", "2026-12-02");
        caso("Corridos que terminam no recesso", "2026-12-09", 10, false, "2026-12-10", "2026-12-11", "2027-01-21");
        // Quarta de Cinzas: CPC 224 par.1 prorroga se o expediente comecar mais tarde (pratica de TJSP/TRFs: inicio 12h-14h).
        caso("Termina na Quarta de Cinzas 10/02/2027 (CPC 224 §1)", "2027-02-02", 3, true, "2027-02-03", "2027-02-04", "2027-02-11");
        // Feriado forense federal (Lei 5.010/66 art. 62): 8/12 e quarta/quinta santa nao estao no calendario fixo.
        caso("Justica Federal: 8/12 (Lei 5.010/66 art.62)", "2026-12-04", 3, true, "2026-12-07", "2026-12-09", "2026-12-11");
        caso("Justica Federal: quarta/quinta santa 2027", "2027-03-22", 3, true, "2027-03-23", "2027-03-29", "2027-03-31");
        // Holidays cadastrados
        cal = new Deadlines.Calendar(Set.of(LocalDate.parse("2026-01-25")));
        caso("Feriado local cadastrado (25/01 SP) - dom 2026, sem efeito", "2026-01-22", 2, true, "2026-01-23", "2026-01-26", "2026-01-27");
        System.out.println("divergencias=" + fail);
    }
}
