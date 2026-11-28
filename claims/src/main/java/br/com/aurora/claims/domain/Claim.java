package br.com.aurora.claims.domain;

import br.com.aurora.claims.domain.ClaimStatus.Completed;
import br.com.aurora.claims.domain.ClaimStatus.Denied;
import br.com.aurora.claims.domain.ClaimStatus.InAdjustment;
import br.com.aurora.claims.domain.ClaimStatus.InInspection;
import br.com.aurora.claims.domain.ClaimStatus.InRepair;
import br.com.aurora.claims.domain.ClaimStatus.Indemnified;
import br.com.aurora.claims.domain.ClaimStatus.RepairAuthorized;
import br.com.aurora.claims.domain.ClaimStatus.Reported;
import br.com.aurora.claims.domain.ClaimStatus.TotalLoss;
import br.com.aurora.shared.domain.Money;

/**
 * A claim and the arrows it may follow (RN07): reported, in inspection, in adjustment, and then repair, total loss or
 * denial. Every step checks where the claim is; a step out of order is refused and changes nothing (INC-04).
 */
public final class Claim {

    private ClaimStatus status;

    private Claim(ClaimStatus status) {
        this.status = status;
    }

    public static Claim report() {
        return new Claim(new Reported());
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

    public void authorizeRepair(Money indemnity) {
        if (!(status instanceof InAdjustment)) {
            throw refused("have a repair authorized");
        }
        status = new RepairAuthorized(indemnity);
    }

    public void declareTotalLoss(Money indemnity) {
        if (!(status instanceof InAdjustment)) {
            throw refused("be declared a total loss");
        }
        status = new TotalLoss(indemnity);
    }

    public void deny() {
        if (!(status instanceof InAdjustment)) {
            throw refused("be denied");
        }
        status = new Denied();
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
        return totalLoss.indemnity();
    }

    private IllegalStateException refused(String step) {
        return new IllegalStateException("a claim " + status.getClass().getSimpleName() + " cannot " + step);
    }
}
