package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.NoticeOutcome;
import java.time.LocalDate;

/**
 * Port: the notices of the claims context. The key repeats in every attempt of the same notice (RN10); what happens
 * after the notice, the tow included, is the claims context's.
 */
public interface ClaimNotices {

    NoticeOutcome report(String key, String policyNumber, String plate, LocalDate eventDate, boolean needsTow);
}
