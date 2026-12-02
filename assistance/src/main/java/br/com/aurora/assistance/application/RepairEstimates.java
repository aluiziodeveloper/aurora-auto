package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.RepairAuthorization;
import br.com.aurora.assistance.domain.RepairEstimate;
import java.util.Optional;
import java.util.UUID;

/** Port: the repair estimates of the claims context. */
public interface RepairEstimates {

    Optional<RepairEstimate> find(UUID id);

    /** AUTHORIZED, NOT_OPEN or UNKNOWN_ESTIMATE. */
    RepairAuthorization.Status authorize(UUID id);
}
