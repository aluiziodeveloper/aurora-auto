package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;

/** Use case: drafts a claim notice from the policyholder's message. */
public final class DraftNotice {

    private final NoticeExtractor extractor;

    public DraftNotice(NoticeExtractor extractor) {
        this.extractor = extractor;
    }

    /** The draft, or an empty one when the model is unavailable: the assistant then asks for every field. */
    public NoticeDraft draft(Question message) {
        try {
            return extractor.extract(message);
        } catch (AssistantModelUnavailable unavailable) {
            return NoticeDraft.EMPTY;
        }
    }
}
