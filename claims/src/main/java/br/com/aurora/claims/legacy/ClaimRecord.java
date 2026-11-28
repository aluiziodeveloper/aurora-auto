package br.com.aurora.claims.legacy;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimEvent;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimStatus.Completed;
import br.com.aurora.claims.domain.ClaimStatus.Denied;
import br.com.aurora.claims.domain.ClaimStatus.InAdjustment;
import br.com.aurora.claims.domain.ClaimStatus.InInspection;
import br.com.aurora.claims.domain.ClaimStatus.InRepair;
import br.com.aurora.claims.domain.ClaimStatus.Indemnified;
import br.com.aurora.claims.domain.ClaimStatus.RepairAuthorized;
import br.com.aurora.claims.domain.ClaimStatus.Reported;
import br.com.aurora.claims.domain.ClaimStatus.TotalLoss;
import br.com.aurora.claims.domain.IdempotencyKey;
import br.com.aurora.claims.domain.NoticeDeadline;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.claims.domain.VehicleCondition;
import br.com.aurora.shared.domain.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/**
 * A claim of the legacy claims service. The service tells it what happened; where the claim stands is up to the
 * {@link Claim} aggregate, which refuses a step out of order (RN07). The only getters left are the ones read from
 * outside.
 */
public class ClaimRecord {

    private final long id;
    private final ClaimNotice notice;
    private final IndemnityTerms terms;
    private final Payments payments = new Payments();
    private final Claim claim;
    private BigDecimal repairEstimate;
    private LossType lossType;
    private BigDecimal indemnity;

    public ClaimRecord(long id, ClaimNotice notice, IndemnityTerms terms) {
        this.id = id;
        this.notice = notice;
        this.terms = terms;
        // The legacy never checked the cover; the use case of lesson 05-03 does. It publishes only the steps of
        // process.
        this.claim = Claim.report(
                new ClaimId(new UUID(0, id)),
                new br.com.aurora.claims.domain.ClaimNotice(
                        new IdempotencyKey("legacy-" + id),
                        notice.policyNumber(),
                        notice.plate(),
                        notice.eventDate(),
                        VehicleCondition.DRIVABLE,
                        notice.noticeDate()),
                PolicyCover.COVERED,
                NoticeDeadline.GENERAL_CONDITIONS);
        claim.pullEvents();
    }

    void inspect() {
        claim.inspect();
    }

    void estimate(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("estimate without amount");
        }
        claim.estimate(new Money(amount));
        repairEstimate = amount;
    }

    void decide() {
        BigDecimal assessed = assessIndemnity();
        decide(new Money(assessed));
        indemnity = assessed;
    }

    private void decide(Money amount) {
        if (lossType.equals(LossType.TOTAL)) {
            claim.declareTotalLoss(amount);
            return;
        }
        claim.authorizeRepair(amount);
    }

    void startRepair() {
        claim.startRepair();
    }

    void finishRepair() {
        claim.finishRepair();
    }

    void pay() {
        payments.add(claim.pay().amount());
    }

    void deny() {
        claim.deny();
    }

    BigDecimal assessIndemnity() {
        if (!isIndemnifiable()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (terms.isTotalLoss(repairEstimate)) {
            lossType = LossType.TOTAL;
            return terms.referenceValue().setScale(2, RoundingMode.HALF_UP);
        }
        lossType = LossType.PARTIAL;
        return terms.partialIndemnity(repairEstimate).setScale(2, RoundingMode.HALF_UP);
    }

    private boolean isIndemnifiable() {
        return getStatus() != ClaimStatus.DENIED && repairEstimate != null && terms.referenceValue() != null;
    }

    List<ClaimEvent> pullEvents() {
        return claim.pullEvents();
    }

    BigDecimal totalPaid() {
        return payments.total();
    }

    public long getId() {
        return id;
    }

    /** Whoever finds a claim through the service may still read who reported it and when. */
    public ClaimNotice getNotice() {
        return notice;
    }

    /** The status the batch knows, read from the aggregate. Sealed: a new status does not compile until it is here. */
    public ClaimStatus getStatus() {
        return switch (claim.status()) {
            case Reported r -> ClaimStatus.REPORTED;
            case InInspection i -> ClaimStatus.IN_INSPECTION;
            case InAdjustment a -> ClaimStatus.IN_ADJUSTMENT;
            case RepairAuthorized a -> ClaimStatus.REPAIR_AUTHORIZED;
            case InRepair r -> ClaimStatus.IN_REPAIR;
            case Completed c -> ClaimStatus.COMPLETED;
            case TotalLoss t -> ClaimStatus.TOTAL_LOSS;
            case Indemnified i -> ClaimStatus.INDEMNIFIED;
            case Denied d -> ClaimStatus.DENIED;
        };
    }

    public LossType getLossType() {
        return lossType;
    }

    public BigDecimal getIndemnity() {
        return indemnity;
    }
}
