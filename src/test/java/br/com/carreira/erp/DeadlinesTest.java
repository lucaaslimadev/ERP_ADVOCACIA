package br.com.carreira.erp;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Casos do calendário forense conferidos na auditoria (auditoria/evidencias/fluxos/harness). */
class DeadlinesTest {
    private final Deadlines.Calendar calendar = new Deadlines.Calendar(Set.of(LocalDate.of(2026, 1, 25)));

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "Sexta antes do recesso 15 úteis,          2026-12-11, 2026-12-14, 2026-12-15, 15, true,  2027-02-04",
        "Início no recesso e Carnaval no meio,     2026-12-17, 2026-12-18, 2027-01-21, 15, true,  2027-02-12",
        "Disponibilizada no recesso 5 úteis,       2027-01-05, 2027-01-21, 2027-01-22, 5,  true,  2027-01-28",
        "Véspera de Sexta Santa e Tiradentes,      2026-04-01, 2026-04-02, 2026-04-06, 15, true,  2026-04-27",
        "Véspera da Consciência Negra,             2026-11-18, 2026-11-19, 2026-11-23, 5,  true,  2026-11-27",
        "Véspera de Corpus Christi,                2026-06-02, 2026-06-03, 2026-06-05, 5,  true,  2026-06-11",
        "Sexta antes do Carnaval,                  2026-02-13, 2026-02-18, 2026-02-19, 5,  true,  2026-02-25",
        "Virada de ano no recesso,                 2027-12-17, 2028-01-21, 2028-01-24, 5,  true,  2028-01-28",
        "Finados numa segunda,                     2026-10-30, 2026-11-03, 2026-11-04, 5,  true,  2026-11-10",
        "Disponibilizada num sábado,               2026-03-07, 2026-03-09, 2026-03-10, 1,  true,  2026-03-10",
        "Corridos 30 dias,                         2026-10-29, 2026-10-30, 2026-11-03, 30, false, 2026-12-02",
        "Corridos que terminam no recesso,         2026-12-09, 2026-12-10, 2026-12-11, 30, false, 2027-01-21",
        "Feriado local cadastrado num domingo,     2026-01-22, 2026-01-23, 2026-01-26, 2,  true,  2026-01-27",
        // CPC art. 224 §1º: expediente reduzido na Quarta de Cinzas não pode ser o último dia
        "Termina na Quarta de Cinzas,              2027-02-02, 2027-02-03, 2027-02-04, 3,  true,  2027-02-11",
        // ...nem o primeiro, mas conta como dia útil no meio do prazo
        "Começa na Quarta de Cinzas,               2027-02-04, 2027-02-05, 2027-02-11, 2,  true,  2027-02-12",
        "Quarta de Cinzas no meio do prazo,        2027-02-03, 2027-02-04, 2027-02-05, 3,  true,  2027-02-11",
    })
    void calculaPrazo(String caso, LocalDate available, LocalDate published, LocalDate starts, int days, boolean business,
                      LocalDate end) {
        Deadlines.Term term = calendar.term(available);
        assertEquals(published, term.publishedOn(), "publicação");
        assertEquals(starts, term.startsOn(), "início");
        assertEquals(end, calendar.deadline(term.startsOn(), days, business), "fim");
    }
}
