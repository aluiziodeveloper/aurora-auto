package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** Use case: drafts a claim notice from the policyholder's message. */
public final class DraftNotice {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private final NoticeExtractor extractor;
    private final Clock clock;

    public DraftNotice(NoticeExtractor extractor, Clock clock) {
        this.extractor = extractor;
        this.clock = clock;
    }

    /**
     * The draft as of today in Brasília, or an empty one when the model is unavailable: the assistant then asks for
     * every field.
     */
    public NoticeDraft draft(Question message) {
        try {
            return extractor.extract(message).asOf(LocalDate.now(clock.withZone(BRASILIA)));
        } catch (AssistantModelUnavailable unavailable) {
            return NoticeDraft.EMPTY;
        }
    }
}
