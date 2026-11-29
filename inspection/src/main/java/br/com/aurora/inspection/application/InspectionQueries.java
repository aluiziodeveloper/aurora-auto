package br.com.aurora.inspection.application;

import br.com.aurora.inspection.domain.Inspection;
import br.com.aurora.shared.domain.Money;
import java.util.Optional;
import java.util.UUID;

/** What the inspection context answers to other contexts. */
public final class InspectionQueries {

    private final InspectionRepository inspections;

    public InspectionQueries(InspectionRepository inspections) {
        this.inspections = inspections;
    }

    /** The damage estimate of the claim's inspection, once completed. */
    public Optional<Money> damageEstimateFor(UUID claim) {
        return inspections.findByClaim(claim).flatMap(Inspection::damageEstimate);
    }
}
