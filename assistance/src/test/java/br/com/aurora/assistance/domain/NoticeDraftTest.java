package br.com.aurora.assistance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class NoticeDraftTest {

    @Test
    void aCompleteDraftMissesNothing() {
        NoticeDraft draft = new NoticeDraft("AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 11, 28));

        assertThat(draft.missing()).isEmpty();
        assertThat(draft.isComplete()).isTrue();
    }

    @Test
    void saysWhatIsMissingInTheOrderTheNoticeAsksForIt() {
        NoticeDraft draft = new NoticeDraft(null, "BRA2E19", null);

        assertThat(draft.missing()).containsExactly(NoticeField.POLICY_NUMBER, NoticeField.EVENT_DATE);
        assertThat(draft.isComplete()).isFalse();
    }

    @Test
    void anEmptyDraftMissesEverything() {
        assertThat(NoticeDraft.EMPTY.missing())
                .containsExactly(NoticeField.POLICY_NUMBER, NoticeField.PLATE, NoticeField.EVENT_DATE);
    }

    @Test
    void refusesABlankField() {
        // A blank plate would count as given, and the assistant would never ask for it.
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new NoticeDraft("AUR-2026-000123", "", null))
                .withMessage("a field of the notice is blank: say null instead");
    }

    @Test
    void anEventDateAfterTodayIsDropped() {
        // No claim happens in the future: the assistant asks for the date again.
        NoticeDraft draft = new NoticeDraft(null, "BRA2E19", LocalDate.of(2026, 11, 30));

        assertThat(draft.asOf(LocalDate.of(2026, 11, 28)).eventDate()).isNull();
        assertThat(draft.asOf(LocalDate.of(2026, 11, 30)).eventDate()).isEqualTo(LocalDate.of(2026, 11, 30));
    }
}
