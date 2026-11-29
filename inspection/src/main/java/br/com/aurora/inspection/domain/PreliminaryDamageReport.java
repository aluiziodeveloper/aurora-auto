package br.com.aurora.inspection.domain;

import java.util.Set;

/**
 * What a photo seems to show, drafted by a model. Preliminary: it goes to the inspector, who reviews it, and it never
 * completes the inspection on its own.
 */
public record PreliminaryDamageReport(
        DamageCause cause, Set<VehicleArea> areas, Severity severity, String description) {

    public PreliminaryDamageReport {
        // The whole vehicle already says every area: the others listed with it add nothing.
        areas = areas.contains(VehicleArea.WHOLE_VEHICLE) ? Set.of(VehicleArea.WHOLE_VEHICLE) : Set.copyOf(areas);
        if (cause == DamageCause.NONE && (!areas.isEmpty() || severity != Severity.NONE)) {
            throw new IllegalArgumentException("a report without damage has no area and no severity");
        }
        if (cause != DamageCause.NONE && (areas.isEmpty() || severity == Severity.NONE)) {
            throw new IllegalArgumentException("a damage has at least one area and a severity");
        }
        if (description.isBlank()) {
            throw new IllegalArgumentException("the report has no description");
        }
    }

    public boolean damaged() {
        return cause != DamageCause.NONE;
    }
}
