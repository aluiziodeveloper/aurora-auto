package br.com.aurora.inspection.application;

import br.com.aurora.inspection.domain.Inspection;
import br.com.aurora.inspection.domain.InspectionId;
import br.com.aurora.shared.domain.Money;

/** Use case: the inspector completes an inspection with the damage estimate, and the context tells it with an event. */
public final class CompleteInspection {

    private final InspectionRepository inspections;
    private final InspectionEvents events;

    public CompleteInspection(InspectionRepository inspections, InspectionEvents events) {
        this.inspections = inspections;
        this.events = events;
    }

    public InspectionReport complete(InspectionId id, Money damageEstimate) {
        Inspection inspection = inspections
                .find(id)
                .orElseThrow(() -> new IllegalArgumentException("Unknown inspection: " + id.value()));
        inspection.complete(damageEstimate);
        inspections.save(inspection);
        events.publish(new InspectionCompleted(inspection.claim(), damageEstimate));
        return new InspectionReport(inspection.claim(), damageEstimate);
    }
}
