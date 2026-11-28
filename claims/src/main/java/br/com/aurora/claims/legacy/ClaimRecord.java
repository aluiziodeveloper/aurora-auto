package br.com.aurora.claims.legacy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A claim of the legacy claims service. The service tells it what happened, and the claim changes itself: the only
 * getters left are the ones read from outside.
 */
public class ClaimRecord {

    private final long id;
    private final ClaimNotice notice;
    private final IndemnityTerms terms;
    private final Payments payments = new Payments();
    private ClaimStatus status = ClaimStatus.REPORTED;
    private BigDecimal repairEstimate;
    private LossType lossType;
    private BigDecimal indemnity;

    public ClaimRecord(long id, ClaimNotice notice, IndemnityTerms terms) {
        this.id = id;
        this.notice = notice;
        this.terms = terms;
    }

    void inspect() {
        status = ClaimStatus.IN_INSPECTION;
    }

    void estimate(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("estimate without amount");
        }
        repairEstimate = amount;
        status = ClaimStatus.IN_ADJUSTMENT;
    }

    void decide() {
        indemnity = assessIndemnity();
        if (lossType.equals(LossType.TOTAL)) {
            status = ClaimStatus.TOTAL_LOSS;
            return;
        }
        status = ClaimStatus.REPAIR_AUTHORIZED;
    }

    void startRepair() {
        status = ClaimStatus.IN_REPAIR;
    }

    void finishRepair() {
        status = ClaimStatus.COMPLETED;
    }

    void pay() {
        payments.add(indemnity);
        status = ClaimStatus.INDEMNIFIED;
    }

    void deny() {
        status = ClaimStatus.DENIED;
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
        return status != ClaimStatus.DENIED && repairEstimate != null && terms.referenceValue() != null;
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

    public ClaimStatus getStatus() {
        return status;
    }

    public LossType getLossType() {
        return lossType;
    }

    public BigDecimal getIndemnity() {
        return indemnity;
    }
}
