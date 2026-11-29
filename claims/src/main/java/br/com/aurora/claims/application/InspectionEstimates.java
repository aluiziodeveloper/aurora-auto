package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.shared.domain.Money;
import java.util.Optional;

/** Port: the damage estimate of the inspection of a claim, once the inspection is completed (RN16). */
public interface InspectionEstimates {

    Optional<Money> estimateFor(ClaimId claim);
}
