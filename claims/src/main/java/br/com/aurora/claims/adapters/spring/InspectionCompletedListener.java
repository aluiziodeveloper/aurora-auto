package br.com.aurora.claims.adapters.spring;

import br.com.aurora.claims.application.AdjustClaim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.inspection.application.InspectionCompleted;
import org.springframework.context.event.EventListener;

/**
 * Input adapter: when an inspection is completed, the claim is adjusted. The inspection context does not know about
 * claims; the claims context listens to it, the direction its dependency already has.
 */
final class InspectionCompletedListener {

    private final AdjustClaim adjustClaim;

    InspectionCompletedListener(AdjustClaim adjustClaim) {
        this.adjustClaim = adjustClaim;
    }

    @EventListener
    void on(InspectionCompleted event) {
        adjustClaim.adjust(new ClaimId(event.claim()), event.damageEstimate());
    }
}
