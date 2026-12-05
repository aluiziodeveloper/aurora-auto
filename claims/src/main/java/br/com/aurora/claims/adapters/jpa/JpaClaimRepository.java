package br.com.aurora.claims.adapters.jpa;

import br.com.aurora.claims.application.ClaimRepository;
import br.com.aurora.claims.application.DuplicateIdempotencyKey;
import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimNotice;
import br.com.aurora.claims.domain.ClaimStatus;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.shared.domain.Money;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;

/** Adapter: the port {@link ClaimRepository} over PostgreSQL. It maps the domain to rows and back, and nothing else. */
public final class JpaClaimRepository implements ClaimRepository {

    private static final String KEY_CONSTRAINT = "uk_claim_idempotency_key";

    private final ClaimJpaRepository rows;

    JpaClaimRepository(ClaimJpaRepository rows) {
        this.rows = rows;
    }

    @Override
    public ClaimId nextId() {
        return new ClaimId(UUID.randomUUID());
    }

    @Override
    public void save(Claim claim) {
        try {
            rows.saveAndFlush(rowOf(claim));
        } catch (DataIntegrityViolationException e) {
            // RN10: the unique key refused it. Any other violation is a bug, and goes up as it came.
            String cause = e.getMostSpecificCause().getMessage();
            if (cause != null && cause.contains(KEY_CONSTRAINT)) {
                throw new DuplicateIdempotencyKey(claim.notice().key());
            }
            throw e;
        }
    }

    @Override
    public Optional<Claim> find(ClaimId id) {
        return rows.findById(id.value()).map(JpaClaimRepository::claimOf);
    }

    @Override
    public Optional<Claim> findByIdempotencyKey(IdempotencyKey key) {
        return rows.findByIdempotencyKey(key.value()).map(JpaClaimRepository::claimOf);
    }

    @Override
    public List<Claim> findByPolicy(String policyNumber) {
        return rows.findByPolicyNumber(policyNumber).stream()
                .map(JpaClaimRepository::claimOf)
                .toList();
    }

    private static ClaimEntity rowOf(Claim claim) {
        ClaimEntity row = new ClaimEntity();
        ClaimNotice notice = claim.notice();
        row.id = claim.id().value();
        row.idempotencyKey = notice.key().value();
        row.policyNumber = notice.policyNumber();
        row.plate = notice.plate();
        row.eventDate = notice.eventDate();
        row.vehicleCondition = notice.vehicle();
        row.reportedOn = notice.reportedOn();
        row.status = nameOf(claim.status());
        row.amount = amountOf(claim.status());
        row.reviewReasons = EnumSet.noneOf(br.com.aurora.claims.domain.ReviewReason.class);
        row.reviewReasons.addAll(claim.reviewReasons());
        return row;
    }

    private static Claim claimOf(ClaimEntity row) {
        ClaimNotice notice = new ClaimNotice(
                new IdempotencyKey(row.idempotencyKey),
                row.policyNumber,
                row.plate,
                row.eventDate,
                row.vehicleCondition,
                row.reportedOn);
        return Claim.restore(new ClaimId(row.id), notice, statusOf(row.status, row.amount), row.reviewReasons);
    }

    private static String nameOf(ClaimStatus status) {
        return switch (status) {
            case ClaimStatus.Reported s -> "REPORTED";
            case ClaimStatus.InInspection s -> "IN_INSPECTION";
            case ClaimStatus.InAdjustment s -> "IN_ADJUSTMENT";
            case ClaimStatus.RepairAuthorized s -> "REPAIR_AUTHORIZED";
            case ClaimStatus.InRepair s -> "IN_REPAIR";
            case ClaimStatus.Completed s -> "COMPLETED";
            case ClaimStatus.TotalLossProposed s -> "TOTAL_LOSS_PROPOSED";
            case ClaimStatus.TotalLoss s -> "TOTAL_LOSS";
            case ClaimStatus.Indemnified s -> "INDEMNIFIED";
            case ClaimStatus.Denied s -> "DENIED";
        };
    }

    private static @Nullable BigDecimal amountOf(ClaimStatus status) {
        return switch (status) {
            case ClaimStatus.InAdjustment s -> s.repairEstimate().amount();
            case ClaimStatus.RepairAuthorized s -> s.indemnity().amount();
            case ClaimStatus.InRepair s -> s.indemnity().amount();
            case ClaimStatus.Completed s -> s.indemnity().amount();
            case ClaimStatus.TotalLossProposed s -> s.indemnity().amount();
            case ClaimStatus.TotalLoss s -> s.indemnity().amount();
            case ClaimStatus.Indemnified s -> s.indemnity().amount();
            case ClaimStatus.Reported s -> null;
            case ClaimStatus.InInspection s -> null;
            case ClaimStatus.Denied s -> null;
        };
    }

    private static ClaimStatus statusOf(String name, @Nullable BigDecimal amount) {
        return switch (name) {
            case "REPORTED" -> new ClaimStatus.Reported();
            case "IN_INSPECTION" -> new ClaimStatus.InInspection();
            case "IN_ADJUSTMENT" -> new ClaimStatus.InAdjustment(money(amount));
            case "REPAIR_AUTHORIZED" -> new ClaimStatus.RepairAuthorized(money(amount));
            case "IN_REPAIR" -> new ClaimStatus.InRepair(money(amount));
            case "COMPLETED" -> new ClaimStatus.Completed(money(amount));
            case "TOTAL_LOSS_PROPOSED" -> new ClaimStatus.TotalLossProposed(money(amount));
            case "TOTAL_LOSS" -> new ClaimStatus.TotalLoss(money(amount));
            case "INDEMNIFIED" -> new ClaimStatus.Indemnified(money(amount));
            case "DENIED" -> new ClaimStatus.Denied();
            default -> throw new IllegalStateException("Unknown claim status in the database: " + name);
        };
    }

    private static Money money(@Nullable BigDecimal amount) {
        if (amount == null) {
            throw new IllegalStateException("A claim status with an amount was saved without one");
        }
        return new Money(amount);
    }
}
