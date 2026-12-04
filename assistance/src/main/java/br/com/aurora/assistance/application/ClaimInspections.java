package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.InspectionOutcome;
import java.util.UUID;

/** Port: the inspection of a claim, asked of the claims context, which moves the claim first (RN07; D69). */
public interface ClaimInspections {

    InspectionOutcome start(UUID claim);
}
