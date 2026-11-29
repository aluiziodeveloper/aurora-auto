package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DraftNoticeTest {

    private static final Question MESSAGE = new Question("Bati o carro hoje. Apólice AUR-2026-000123, placa BRA2E19.");

    // 22:00 of 28/11 in Brasília, already 29/11 in UTC.
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-29T01:00:00Z"), ZoneOffset.UTC);

    @Test
    void returnsWhatTheExtractorFound() {
        NoticeDraft found = new NoticeDraft("AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 11, 28));

        assertThat(new DraftNotice(message -> found, CLOCK).draft(MESSAGE)).isEqualTo(found);
    }

    @Test
    void startsFromAnEmptyDraftWhenTheModelIsUnavailable() {
        DraftNotice draftNotice = new DraftNotice(
                message -> {
                    throw new AssistantModelUnavailable(new IllegalStateException("connection refused"));
                },
                CLOCK);

        assertThat(draftNotice.draft(MESSAGE)).isEqualTo(NoticeDraft.EMPTY);
    }

    @Test
    void dropsAnEventDateAfterTodayInBrasilia() {
        NoticeDraft found = new NoticeDraft("AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 11, 29));

        assertThat(new DraftNotice(message -> found, CLOCK).draft(MESSAGE).eventDate())
                .isNull();
    }
}
