package br.com.aurora.inspection.application;

import br.com.aurora.inspection.domain.Inspection;
import br.com.aurora.inspection.domain.InspectionId;
import java.util.UUID;

/** Use case: schedule the inspection of a claim. A claim has one inspection: asking again returns the same one. */
public final class ScheduleInspection {

    private final InspectionRepository inspections;

    public ScheduleInspection(InspectionRepository inspections) {
        this.inspections = inspections;
    }

    public InspectionId schedule(UUID claim, String policyNumber, String plate) {
        return inspections.findByClaim(claim).map(Inspection::id).orElseGet(() -> {
            Inspection inspection = Inspection.schedule(inspections.nextId(), claim, policyNumber, plate);
            inspections.save(inspection);
            return inspection.id();
        });
    }
}
