package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import java.util.List;
import java.util.Optional;

/** Port: where the repair estimates are kept. */
public interface RepairEstimateRepository {

    RepairEstimateId nextId();

    void save(RepairEstimate estimate);

    Optional<RepairEstimate> find(RepairEstimateId id);

    List<RepairEstimate> findByClaim(ClaimId claim);
}
