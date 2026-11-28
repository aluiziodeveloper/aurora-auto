package br.com.aurora.claims.adapters.inspection;

import br.com.aurora.claims.application.InspectionRequests;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.inspection.application.ScheduleInspection;

/** Adapter: asks the inspection context to schedule the inspection of a claim. */
public final class InspectionContextGateway implements InspectionRequests {

    private final ScheduleInspection scheduleInspection;

    public InspectionContextGateway(ScheduleInspection scheduleInspection) {
        this.scheduleInspection = scheduleInspection;
    }

    @Override
    public void schedule(ClaimId claim, String plate) {
        scheduleInspection.schedule(claim.value(), plate);
    }
}
