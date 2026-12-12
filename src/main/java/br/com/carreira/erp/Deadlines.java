package br.com.carreira.erp;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Calendário forense para estimar prazos a partir de uma publicação do DJEN.
 * Regras: disponibilização no dia D; publicação = 1º dia útil seguinte (Lei 11.419/2006, art. 4º, §3º);
 * o prazo começa no 1º dia útil após a publicação (§4º) e esse é o dia 1 da contagem (CPC art. 224).
 * Não contam: fins de semana, feriados nacionais, Carnaval, Sexta-feira Santa, Corpus Christi,
 * o recesso de 20/12 a 20/01 (CPC art. 220) e os feriados cadastrados na tabela holidays.
 * A Quarta-feira de Cinzas tem expediente reduzido: conta como dia útil no meio do prazo, mas não pode ser
 * o primeiro nem o último dia (CPC art. 224 §1º), que passam para o dia útil seguinte.
 * É uma estimativa para a agenda: a conferência final do prazo é do advogado.
 */
@Component
class Deadlines {
    private static final List<MonthDay> NATIONAL = List.of(
        MonthDay.of(1, 1), MonthDay.of(4, 21), MonthDay.of(5, 1), MonthDay.of(9, 7), MonthDay.of(10, 12),
        MonthDay.of(11, 2), MonthDay.of(11, 15), MonthDay.of(11, 20), MonthDay.of(12, 25));

    private final Store store;

    Deadlines(Store store) {
        this.store = store;
    }

    record Term(LocalDate publishedOn, LocalDate startsOn) {}

    /** Calendário carregado uma vez por operação, para não consultar o banco a cada dia. */
    Calendar calendar() {
        Set<LocalDate> local = new HashSet<>(store.sql("select day from holidays").query(LocalDate.class).list());
        return new Calendar(local);
    }

    static final class Calendar {
        private final Set<LocalDate> local;

        Calendar(Set<LocalDate> local) {
            this.local = local;
        }

        boolean businessDay(LocalDate day) {
            if (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) return false;
            if (recess(day) || local.contains(day) || NATIONAL.contains(MonthDay.from(day))) return false;
            LocalDate easter = easter(day.getYear());
            return !(day.equals(easter.minusDays(48)) || day.equals(easter.minusDays(47))
                || day.equals(easter.minusDays(2)) || day.equals(easter.plusDays(60)));
        }

        LocalDate nextBusinessDay(LocalDate day) {
            LocalDate next = day.plusDays(1);
            while (!businessDay(next)) next = next.plusDays(1);
            return next;
        }

        /** Expediente reduzido (Quarta-feira de Cinzas): não serve de começo nem de vencimento. */
        static boolean reducedHours(LocalDate day) {
            return day.equals(easter(day.getYear()).minusDays(46));
        }

        private LocalDate notReduced(LocalDate day) {
            while (!businessDay(day) || reducedHours(day)) day = day.plusDays(1);
            return day;
        }

        Term term(LocalDate madeAvailableOn) {
            LocalDate published = nextBusinessDay(madeAvailableOn);
            return new Term(published, notReduced(nextBusinessDay(published)));
        }

        /** Último dia do prazo de {@code days} dias, contando {@code startsOn} como o dia 1. */
        LocalDate deadline(LocalDate startsOn, int days, boolean businessDays) {
            LocalDate day = notReduced(startsOn);
            if (businessDays) {
                for (int counted = 1; counted < days; counted++) day = nextBusinessDay(day);
                return notReduced(day);
            }
            return notReduced(day.plusDays(days - 1L));
        }

        private static boolean recess(LocalDate day) {
            int month = day.getMonthValue();
            int date = day.getDayOfMonth();
            return (month == 12 && date >= 20) || (month == 1 && date <= 20);
        }
    }

    /** Domingo de Páscoa (algoritmo de Meeus/Jones/Butcher). */
    static LocalDate easter(int year) {
        int a = year % 19, b = year / 100, c = year % 100, d = b / 4, e = b % 4;
        int f = (b + 8) / 25, g = (b - f + 1) / 3, h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31, day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }
}
