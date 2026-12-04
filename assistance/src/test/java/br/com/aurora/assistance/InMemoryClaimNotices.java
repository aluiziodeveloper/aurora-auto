package br.com.aurora.assistance;

import br.com.aurora.assistance.application.ClaimNotices;
import br.com.aurora.assistance.domain.NoticeOutcome;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;

/** The notices of the claims API, in memory: what the agent sent, and the outcome the test chose. */
final class InMemoryClaimNotices implements ClaimNotices {

    record Sent(String key, String policyNumber, String plate, LocalDate eventDate, boolean needsTow) {}

    final List<Sent> sent = new CopyOnWriteArrayList<>();
    // With no outcome chosen, the claim is reported, and the tow is asked for a car that does not run, as the claims
    // context does.
    volatile @Nullable NoticeOutcome outcome;

    @Override
    public NoticeOutcome report(String key, String policyNumber, String plate, LocalDate eventDate, boolean needsTow) {
        sent.add(new Sent(key, policyNumber, plate, eventDate, needsTow));
        NoticeOutcome chosen = outcome;
        return chosen != null
                ? chosen
                : new NoticeOutcome.Reported(UUID.fromString("7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e"), needsTow);
    }
}
