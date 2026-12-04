package br.com.aurora.inspection.application;

import br.com.aurora.inspection.domain.Inspection;
import br.com.aurora.shared.domain.Money;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/** What the inspection context answers to other contexts. */
public final class InspectionQueries {

    private final InspectionRepository inspections;

    public InspectionQueries(InspectionRepository inspections) {
        this.inspections = inspections;
    }

    /**
     * Where the claim's inspection is, if the claim has one and the reader may read its policy (RN03, lesson 13-08).
     * An inspection of someone else is answered as no inspection.
     */
    public Optional<InspectionProgress> progressOf(UUID claim, Predicate<String> mayReadPolicy) {
        return inspections
                .findByClaim(claim)
                .filter(inspection -> mayReadPolicy.test(inspection.policyNumber()))
                .map(inspection -> inspection.damageEstimate().isPresent()
                        ? InspectionProgress.COMPLETED
                        : InspectionProgress.SCHEDULED);
    }

    /** The damage estimate of the claim's inspection, once completed. */
    public Optional<Money> damageEstimateFor(UUID claim) {
        return inspections.findByClaim(claim).flatMap(Inspection::damageEstimate);
    }
}
