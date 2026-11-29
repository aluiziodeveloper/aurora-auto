package br.com.aurora.inspection.application;

import br.com.aurora.inspection.domain.Inspection;
import br.com.aurora.inspection.domain.InspectionId;
import br.com.aurora.inspection.domain.PreliminaryDamageReport;
import java.util.Optional;

/** Use case: a preliminary report of a damage photo, kept with the inspection for the inspector to review. */
public final class DraftDamageReport {

    private final InspectionRepository inspections;
    private final DamagePhotoReader reader;

    public DraftDamageReport(InspectionRepository inspections, DamagePhotoReader reader) {
        this.inspections = inspections;
        this.reader = reader;
    }

    public Optional<PreliminaryDamageReport> draft(InspectionId id, DamagePhoto photo) {
        Inspection inspection = inspections
                .find(id)
                .orElseThrow(() -> new IllegalArgumentException("Unknown inspection: " + id.value()));
        Optional<PreliminaryDamageReport> report = reader.read(photo);
        report.ifPresent(found -> {
            inspection.addPreliminaryReport(found);
            inspections.save(inspection);
        });
        return report;
    }
}
