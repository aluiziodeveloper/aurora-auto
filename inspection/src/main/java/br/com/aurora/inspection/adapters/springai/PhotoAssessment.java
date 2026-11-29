package br.com.aurora.inspection.adapters.springai;

import br.com.aurora.inspection.domain.DamageCause;
import br.com.aurora.inspection.domain.PreliminaryDamageReport;
import br.com.aurora.inspection.domain.Severity;
import br.com.aurora.inspection.domain.VehicleArea;
import java.util.List;
import java.util.Set;

/**
 * The JSON the model fills in for a photo. Spring AI derives its schema from this record; the domain never sees it.
 * No field is {@code @Nullable}: a nullable field is optional in the schema, and under Ollama's format the model
 * left the areas out of every photo (lesson 06-09).
 */
record PhotoAssessment(DamageCause cause, List<VehicleArea> areas, Severity severity, String description) {

    /** The report, when the answer has every field; the domain refuses one that contradicts itself. */
    @SuppressWarnings("NullAway") // Jackson may still leave a field null, whatever the schema says.
    PreliminaryDamageReport toReport() {
        if (cause == null || areas == null || severity == null || description == null) {
            throw new IllegalArgumentException("the answer misses a field: " + this);
        }
        return new PreliminaryDamageReport(cause, Set.copyOf(areas), severity, description);
    }
}
