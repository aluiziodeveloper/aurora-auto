package br.com.aurora.claims.domain;

import br.com.aurora.claims.domain.ClaimEvent.ClaimDenied;
import br.com.aurora.claims.domain.ClaimEvent.ClaimReported;
import br.com.aurora.claims.domain.ClaimEvent.IndemnityPaid;
import br.com.aurora.claims.domain.ClaimEvent.MarkedForReview;
import br.com.aurora.claims.domain.ClaimEvent.RepairApproved;
import br.com.aurora.claims.domain.ClaimEvent.TotalLossDeclared;
import br.com.aurora.claims.domain.ClaimStatus.Completed;
import br.com.aurora.claims.domain.ClaimStatus.Denied;
import br.com.aurora.claims.domain.ClaimStatus.InAdjustment;
import br.com.aurora.claims.domain.ClaimStatus.InInspection;
import br.com.aurora.claims.domain.ClaimStatus.InRepair;
import br.com.aurora.claims.domain.ClaimStatus.Indemnified;
import br.com.aurora.claims.domain.ClaimStatus.RepairAuthorized;
import br.com.aurora.claims.domain.ClaimStatus.Reported;
import br.com.aurora.claims.domain.ClaimStatus.TotalLoss;
import br.com.aurora.claims.domain.ClaimStatus.TotalLossProposed;
import br.com.aurora.shared.domain.Money;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A claim and the arrows it may follow (RN07): reported, in inspection, in adjustment, and then repair, total loss or
 * denial. Every step checks where the claim is; a step out of order is refused and changes nothing (INC-04). The
 * decision and the payment are recorded as events, for whoever publishes them to pull.
 */
public final class Claim {

    private final ClaimId id;
    private final ClaimNotice notice;
    private final Set<ReviewReason> reviewReasons = EnumSet.noneOf(ReviewReason.class);
    private ClaimStatus status = new Reported();
    private final List<ClaimEvent> events = new ArrayList<>();

    private Claim(ClaimId id, ClaimNotice notice) {
        this.id = id;
        this.notice = notice;
    }

    /**
     * A claim as a repository saved it: its notice, its status and its reasons, with no event to publish. Only
     * repositories call it; a new claim comes from {@link #report}.
     */
    public static Claim restore(ClaimId id, ClaimNotice notice, ClaimStatus status, Set<ReviewReason> reviewReasons) {
        Claim claim = new Claim(id, notice);
        claim.status = status;
        claim.reviewReasons.addAll(reviewReasons);
        return claim;
    }

    /**
     * RN01: only a notice that the policy covers becomes a claim. RN06: a late notice is not refused; the claim goes to
     * review with the reason.
     */
    public static Claim report(ClaimId id, ClaimNotice notice, PolicyCover cover, NoticeDeadline deadline) {
        if (cover != PolicyCover.COVERED) {
            throw new NoticeRefused(cover);
        }
        Claim claim = new Claim(id, notice);
        if (deadline.isLate(notice.eventDate(), notice.reportedOn())) {
            claim.reviewReasons.add(ReviewReason.LATE_NOTICE);
        }
        claim.events.add(new ClaimReported(notice));
        return claim;
    }

    public ClaimId id() {
        return id;
    }

    public ClaimNotice notice() {
        return notice;
    }

    /** In the order of {@link ReviewReason}, the same on every run: {@code Set.copyOf} would not keep any order. */
    public Set<ReviewReason> reviewReasons() {
        return Collections.unmodifiableSet(EnumSet.copyOf(reviewReasons));
    }

    /**
     * RN16: a signal marks the claim for a person's review and changes nothing else. Only the reasons the claim did
     * not have yet are recorded, so screening twice does not mark twice.
     */
    public void markForReview(Set<ReviewReason> reasons) {
        Set<ReviewReason> added = EnumSet.noneOf(ReviewReason.class);
        for (ReviewReason reason : reasons) {
            if (reviewReasons.add(reason)) {
                added.add(reason);
            }
        }
        if (!added.isEmpty()) {
            events.add(new MarkedForReview(added));
        }
    }

    public ClaimStatus status() {
        return status;
    }

    public void inspect() {
        if (!(status instanceof Reported)) {
            throw refused("be inspected");
        }
        status = new InInspection();
    }

    public void estimate(Money repairEstimate) {
        if (!(status instanceof InInspection)) {
            throw refused("receive an estimate");
        }
        status = new InAdjustment(repairEstimate);
    }

    /**
     * The adjustment: the policy's assessment of the estimate decides the arrow out of adjustment (RN07). A loss the
     * policy does not cover is denied. RN16 (lesson 15-07; INC-15): a claim marked for review waits in adjustment, and
     * the arrow out of it is a person's. RN02 (lesson 15-10): a total loss is only proposed; the adjuster declares it.
     */
    public void adjust(PolicyAssessment assessment) {
        if (!(status instanceof InAdjustment)) {
            throw refused("be adjusted");
        }
        if (!reviewReasons.isEmpty()) {
            return;
        }
        switch (assessment) {
            case PolicyAssessment.TotalLossIndemnity total -> proposeTotalLoss(total.indemnity());
            case PolicyAssessment.RepairIndemnity repair -> authorizeRepair(repair.indemnity());
            case PolicyAssessment.NotCovered notCovered -> deny();
        }
    }

    public void authorizeRepair(Money indemnity) {
        if (!(status instanceof InAdjustment)) {
            throw refused("have a repair authorized");
        }
        status = new RepairAuthorized(indemnity);
        events.add(new RepairApproved(indemnity));
    }

    /** RN02 (lesson 15-10): the total loss the policy assessed, waiting for the adjuster. No event: nothing happened. */
    public void proposeTotalLoss(Money indemnity) {
        if (!(status instanceof InAdjustment)) {
            throw refused("have a total loss proposed");
        }
        status = new TotalLossProposed(indemnity);
    }

    /**
     * RN02 (lesson 15-10): the adjuster declares the proposed total loss, with the indemnity the policy assessed, once.
     * Only here a claim becomes a total loss, and only from here it may be paid.
     */
    public void declareTotalLoss() {
        if (!(status instanceof TotalLossProposed proposed)) {
            throw refused("be declared a total loss");
        }
        status = new TotalLoss(proposed.indemnity());
        events.add(new TotalLossDeclared(proposed.indemnity()));
    }

    public void deny() {
        if (!(status instanceof InAdjustment)) {
            throw refused("be denied");
        }
        status = new Denied();
        events.add(new ClaimDenied());
    }

    public void startRepair() {
        if (!(status instanceof RepairAuthorized authorized)) {
            throw refused("start a repair");
        }
        status = new InRepair(authorized.indemnity());
    }

    public void finishRepair() {
        if (!(status instanceof InRepair repair)) {
            throw refused("finish a repair");
        }
        status = new Completed(repair.indemnity());
    }

    /** Pays the total loss indemnity, once: an indemnified claim is not a total loss anymore. */
    public Money pay() {
        if (!(status instanceof TotalLoss totalLoss)) {
            throw refused("be paid");
        }
        status = new Indemnified(totalLoss.indemnity());
        events.add(new IndemnityPaid(totalLoss.indemnity()));
        return totalLoss.indemnity();
    }

    /** The events recorded since the last pull, oldest first. Pulling empties them: each event is published once. */
    public List<ClaimEvent> pullEvents() {
        List<ClaimEvent> pulled = List.copyOf(events);
        events.clear();
        return pulled;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof Claim claim && id.equals(claim.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    private ClaimStepRefused refused(String step) {
        return new ClaimStepRefused("a claim " + status.getClass().getSimpleName() + " cannot " + step);
    }
}
