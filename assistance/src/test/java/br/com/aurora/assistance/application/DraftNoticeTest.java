package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DraftNoticeTest {

    private static final Question MESSAGE = new Question("Bati o carro hoje. Apólice AUR-2026-000123, placa BRA2E19.");

    @Test
    void returnsWhatTheExtractorFound() {
        NoticeDraft found = new NoticeDraft("AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 11, 28));

        assertThat(new DraftNotice(message -> found).draft(MESSAGE)).isEqualTo(found);
    }

    @Test
    void startsFromAnEmptyDraftWhenTheModelIsUnavailable() {
        DraftNotice draftNotice = new DraftNotice(message -> {
            throw new AssistantModelUnavailable(new IllegalStateException("connection refused"));
        });

        assertThat(draftNotice.draft(MESSAGE)).isEqualTo(NoticeDraft.EMPTY);
    }
}
