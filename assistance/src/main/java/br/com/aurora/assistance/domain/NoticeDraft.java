package br.com.aurora.assistance.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What the assistant took from the policyholder's words toward a claim notice. A field nobody said stays null: the
 * assistant asks for it, and never fills it in. The claims context checks the values when the notice is reported.
 */
public record NoticeDraft(
        @Nullable String policyNumber,
        @Nullable String plate,
        @Nullable LocalDate eventDate) {

    public static final NoticeDraft EMPTY = new NoticeDraft(null, null, null);

    public NoticeDraft {
        if (isBlank(policyNumber) || isBlank(plate)) {
            throw new IllegalArgumentException("a field of the notice is blank: say null instead");
        }
    }

    private static boolean isBlank(@Nullable String field) {
        return field != null && field.isBlank();
    }

    public List<NoticeField> missing() {
        List<NoticeField> missing = new ArrayList<>();
        if (policyNumber == null) {
            missing.add(NoticeField.POLICY_NUMBER);
        }
        if (plate == null) {
            missing.add(NoticeField.PLATE);
        }
        if (eventDate == null) {
            missing.add(NoticeField.EVENT_DATE);
        }
        return List.copyOf(missing);
    }

    public boolean isComplete() {
        return missing().isEmpty();
    }

    /** The draft as of today: an event date after today is dropped, because no claim happens in the future. */
    public NoticeDraft asOf(LocalDate today) {
        if (eventDate != null && eventDate.isAfter(today)) {
            return new NoticeDraft(policyNumber, plate, null);
        }
        return this;
    }
}
