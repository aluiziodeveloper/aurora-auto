package br.com.aurora.claims.adapters.memory;

import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Adapter: the repair estimates in memory, in the order they were first saved. A map whose order changes from run to
 * run makes a test that reads more than one estimate pass or fail by chance (lesson 05-11).
 */
public final class InMemoryRepairEstimateRepository implements RepairEstimateRepository {

    private final Map<RepairEstimateId, RepairEstimate> estimates = new LinkedHashMap<>();

    @Override
    public RepairEstimateId nextId() {
        return new RepairEstimateId(UUID.randomUUID());
    }

    @Override
    public synchronized void save(RepairEstimate estimate) {
        estimates.put(estimate.id(), estimate);
    }

    @Override
    public synchronized Optional<RepairEstimate> find(RepairEstimateId id) {
        return Optional.ofNullable(estimates.get(id));
    }

    @Override
    public synchronized List<RepairEstimate> findByClaim(ClaimId claim) {
        return estimates.values().stream()
                .filter(estimate -> estimate.claim().equals(claim))
                .toList();
    }
}
