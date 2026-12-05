package br.com.aurora.claims.adapters.jpa;

import br.com.aurora.claims.application.RepairEstimateRepository;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.EstimateStatus;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.shared.domain.Money;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Adapter: the port {@link RepairEstimateRepository} over PostgreSQL (lesson 15-09). An estimate that waits for the
 * adjuster outlives the process that parked it.
 */
public final class JpaRepairEstimateRepository implements RepairEstimateRepository {

    private final RepairEstimateJpaRepository rows;

    JpaRepairEstimateRepository(RepairEstimateJpaRepository rows) {
        this.rows = rows;
    }

    @Override
    public RepairEstimateId nextId() {
        return new RepairEstimateId(UUID.randomUUID());
    }

    @Override
    public void save(RepairEstimate estimate) {
        rows.saveAndFlush(rowOf(estimate));
    }

    @Override
    public Optional<RepairEstimate> find(RepairEstimateId id) {
        return rows.findById(id.value()).map(JpaRepairEstimateRepository::estimateOf);
    }

    @Override
    public List<RepairEstimate> findByClaim(ClaimId claim) {
        return rows.findByClaimId(claim.value()).stream()
                .map(JpaRepairEstimateRepository::estimateOf)
                .toList();
    }

    private static RepairEstimateEntity rowOf(RepairEstimate estimate) {
        RepairEstimateEntity row = new RepairEstimateEntity();
        row.id = estimate.id().value();
        row.claimId = estimate.claim().value();
        row.shop = estimate.shop();
        row.amount = estimate.amount().amount();
        row.replaces = estimate.replaces().map(RepairEstimateId::value).orElse(null);
        row.status = switch (estimate.status()) {
            case EstimateStatus.Open s -> "OPEN";
            case EstimateStatus.AwaitingAdjuster s -> "AWAITING_ADJUSTER";
            case EstimateStatus.Authorized s -> "AUTHORIZED";
            case EstimateStatus.Superseded s -> "SUPERSEDED";
        };
        row.supersededBy = estimate.status() instanceof EstimateStatus.Superseded superseded
                ? superseded.by().value()
                : null;
        return row;
    }

    private static RepairEstimate estimateOf(RepairEstimateEntity row) {
        return RepairEstimate.restore(
                new RepairEstimateId(row.id),
                new ClaimId(row.claimId),
                row.shop,
                Money.of(row.amount.toPlainString()),
                row.replaces == null ? null : new RepairEstimateId(row.replaces),
                statusOf(row.status, row.supersededBy));
    }

    private static EstimateStatus statusOf(String name, @Nullable UUID supersededBy) {
        return switch (name) {
            case "OPEN" -> new EstimateStatus.Open();
            case "AWAITING_ADJUSTER" -> new EstimateStatus.AwaitingAdjuster();
            case "AUTHORIZED" -> new EstimateStatus.Authorized();
            case "SUPERSEDED" -> {
                if (supersededBy == null) {
                    throw new IllegalStateException("A superseded estimate without the one that superseded it");
                }
                yield new EstimateStatus.Superseded(new RepairEstimateId(supersededBy));
            }
            default -> throw new IllegalStateException("Unknown estimate status in the database: " + name);
        };
    }
}
