package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;

/** Port: takes the claim notice fields out of what the policyholder wrote. */
public interface NoticeExtractor {

    /**
     * Returns the fields written in the message; a field not in it is null.
     *
     * @throws AssistantModelUnavailable when the model could not be reached
     */
    NoticeDraft extract(Question message);
}
