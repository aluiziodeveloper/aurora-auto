package br.com.aurora.claims.adapters.memory;

import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Adapter: the repair estimates in memory. */
public final class InMemoryRepairEstimateRepository implements RepairEstimateRepository {

    private final Map<RepairEstimateId, RepairEstimate> estimates = new ConcurrentHashMap<>();

    @Override
    public RepairEstimateId nextId() {
        return new RepairEstimateId(UUID.randomUUID());
    }

    @Override
    public void save(RepairEstimate estimate) {
        estimates.put(estimate.id(), estimate);
    }

    @Override
    public Optional<RepairEstimate> find(RepairEstimateId id) {
        return Optional.ofNullable(estimates.get(id));
    }

    @Override
    public List<RepairEstimate> findByClaim(ClaimId claim) {
        return estimates.values().stream()
                .filter(estimate -> estimate.claim().equals(claim))
                .toList();
    }
}
