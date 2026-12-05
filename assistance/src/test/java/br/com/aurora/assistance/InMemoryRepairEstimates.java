package br.com.aurora.assistance;

import br.com.aurora.assistance.application.RepairEstimates;
import br.com.aurora.assistance.domain.RepairAuthorization;
import br.com.aurora.assistance.domain.RepairEstimate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The repair estimates of the claims API, in memory, for the tests that start the assistant. */
final class InMemoryRepairEstimates implements RepairEstimates {

    private final Map<UUID, RepairEstimate> estimates = new ConcurrentHashMap<>();

    void save(RepairEstimate estimate) {
        estimates.put(estimate.id(), estimate);
    }

    @Override
    public Optional<RepairEstimate> find(UUID id) {
        return Optional.ofNullable(estimates.get(id));
    }

    @Override
    public RepairAuthorization.Status authorize(UUID id) {
        RepairEstimate estimate = estimates.get(id);
        if (estimate == null) {
            return RepairAuthorization.Status.UNKNOWN_ESTIMATE;
        }
        if (estimate.status() != RepairEstimate.Status.OPEN) {
            return RepairAuthorization.Status.NOT_OPEN;
        }
        estimates.put(id, estimate.authorized());
        return RepairAuthorization.Status.AUTHORIZED;
    }

    // RN02 (lesson 15-09): the back office parks the open estimate for the adjuster; asked twice, it is one request.
    @Override
    public void awaitAdjuster(UUID id) {
        estimates.computeIfPresent(
                id,
                (key, estimate) ->
                        estimate.status() == RepairEstimate.Status.OPEN ? estimate.awaitingAdjuster() : estimate);
    }
}
