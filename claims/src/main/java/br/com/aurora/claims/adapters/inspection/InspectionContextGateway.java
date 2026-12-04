package br.com.aurora.claims.adapters.inspection;

import br.com.aurora.claims.application.InspectionEstimates;
import br.com.aurora.claims.application.InspectionRequests;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.inspection.application.InspectionQueries;
import br.com.aurora.inspection.application.ScheduleInspection;
import br.com.aurora.shared.domain.Money;
import java.util.Optional;

/** Adapter: asks the inspection context to schedule an inspection, and for the estimate of a completed one. */
public final class InspectionContextGateway implements InspectionRequests, InspectionEstimates {

    private final ScheduleInspection scheduleInspection;
    private final InspectionQueries inspectionQueries;

    public InspectionContextGateway(ScheduleInspection scheduleInspection, InspectionQueries inspectionQueries) {
        this.scheduleInspection = scheduleInspection;
        this.inspectionQueries = inspectionQueries;
    }

    @Override
    public void schedule(ClaimId claim, String policyNumber, String plate) {
        scheduleInspection.schedule(claim.value(), policyNumber, plate);
    }

    @Override
    public Optional<Money> estimateFor(ClaimId claim) {
        return inspectionQueries.damageEstimateFor(claim.value());
    }
}
