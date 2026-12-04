package br.com.aurora.assistance;

import br.com.aurora.assistance.application.ClaimInspections;
import br.com.aurora.assistance.domain.InspectionOutcome;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** The inspections of the claims API, in memory: a claim goes to inspection once, as RN07 allows. */
final class InMemoryClaimInspections implements ClaimInspections {

    final List<UUID> started = new CopyOnWriteArrayList<>();

    @Override
    public InspectionOutcome start(UUID claim) {
        if (started.contains(claim)) {
            return InspectionOutcome.ALREADY_UNDER_WAY;
        }
        started.add(claim);
        return InspectionOutcome.SCHEDULED;
    }
}
