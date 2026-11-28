package br.com.aurora.claims.domain;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * RN06: how many calendar days after the event a notice is on time. A late notice is not refused: the claim goes to
 * review with the reason.
 */
public record NoticeDeadline(int days) {

    /** The Aurora general conditions (fictitious): 30 calendar days. */
    public static final NoticeDeadline GENERAL_CONDITIONS = new NoticeDeadline(30);

    /** The calendar days are counted in Brasília time, wherever the server runs. */
    public static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    public NoticeDeadline {
        if (days < 1) {
            throw new IllegalArgumentException("A notice deadline has at least one day: " + days);
        }
    }

    public boolean isLate(LocalDate eventDate, LocalDate reportedOn) {
        return reportedOn.isAfter(eventDate.plusDays(days));
    }
}
