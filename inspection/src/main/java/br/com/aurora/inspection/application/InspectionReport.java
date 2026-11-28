package br.com.aurora.inspection.application;

import br.com.aurora.shared.domain.Money;
import java.util.UUID;

/** What a completed inspection tells the claim it belongs to. */
public record InspectionReport(UUID claim, Money damageEstimate) {}
