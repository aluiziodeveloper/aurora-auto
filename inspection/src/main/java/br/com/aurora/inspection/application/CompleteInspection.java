package br.com.aurora.inspection.application;

import br.com.aurora.inspection.domain.Inspection;
import br.com.aurora.inspection.domain.InspectionId;
import br.com.aurora.shared.domain.Money;

/** Use case: the inspector completes an inspection with the damage estimate. */
public final class CompleteInspection {

    private final InspectionRepository inspections;

    public CompleteInspection(InspectionRepository inspections) {
        this.inspections = inspections;
    }

    public InspectionReport complete(InspectionId id, Money damageEstimate) {
        Inspection inspection = inspections
                .find(id)
                .orElseThrow(() -> new IllegalArgumentException("Unknown inspection: " + id.value()));
        inspection.complete(damageEstimate);
        inspections.save(inspection);
        return new InspectionReport(inspection.claim(), damageEstimate);
    }
}
