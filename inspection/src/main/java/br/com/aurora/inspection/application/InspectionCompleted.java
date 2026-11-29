package br.com.aurora.inspection.application;

import br.com.aurora.shared.domain.Money;
import java.util.UUID;

/** Event: an inspection was completed, with the damage estimate, for whoever needs it (the adjustment of the claim). */
public record InspectionCompleted(UUID claim, Money damageEstimate) {}
