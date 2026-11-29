package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.NoticeDraft;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** The JSON the model fills in. Spring AI derives its schema from this record; the domain never sees it. */
record ExtractedNotice(
        @Nullable String policyNumber,
        @Nullable String plate,
        @Nullable LocalDate eventDate) {

    NoticeDraft toDraft() {
        return new NoticeDraft(given(policyNumber), given(plate), eventDate);
    }

    // The model sometimes writes "" for a field nobody said (lesson 06-07): for the domain, that is null.
    private static @Nullable String given(@Nullable String field) {
        return field == null || field.isBlank() ? null : field;
    }
}
