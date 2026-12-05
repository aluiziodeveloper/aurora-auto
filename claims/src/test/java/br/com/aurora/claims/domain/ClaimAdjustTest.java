package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.domain.ClaimStatus.Denied;
import br.com.aurora.claims.domain.ClaimStatus.InAdjustment;
import br.com.aurora.claims.domain.ClaimStatus.RepairAuthorized;
import br.com.aurora.claims.domain.ClaimStatus.TotalLoss;
import br.com.aurora.shared.domain.Money;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClaimAdjustTest {

    private static Claim inAdjustment(String estimate) {
        Claim claim = TestClaims.reported();
        claim.inspect();
        claim.estimate(Money.of(estimate));
        return claim;
    }

    @Test
    void aTotalLossAssessmentDeclaresTheTotalLoss() {
        Claim claim = inAdjustment("47300.00");

        claim.adjust(new PolicyAssessment.TotalLossIndemnity(Money.of("58400.00")));

        assertThat(claim.status()).isEqualTo(new TotalLoss(Money.of("58400.00")));
    }

    @Test
    void aRepairAssessmentAuthorizesTheRepair() {
        Claim claim = inAdjustment("8000.00");

        claim.adjust(new PolicyAssessment.RepairIndemnity(Money.of("5500.00")));

        assertThat(claim.status()).isEqualTo(new RepairAuthorized(Money.of("5500.00")));
    }

    @Test
    void aLossThePolicyDoesNotCoverIsDenied() {
        Claim claim = inAdjustment("8000.00");

        claim.adjust(new PolicyAssessment.NotCovered());

        assertThat(claim.status()).isEqualTo(new Denied());
    }

    @Test
    void aClaimIsAdjustedOnlyInAdjustment() {
        Claim claim = TestClaims.reported();

        assertThatThrownBy(() -> claim.adjust(new PolicyAssessment.NotCovered()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim Reported cannot be adjusted");
    }

    // RN16 (lesson 15-07; INC-15): a claim marked for review waits in adjustment, and the arrow out of it is a
    // person's.
    @Test
    void aClaimMarkedForReviewWaitsForAPersonInAdjustment() {
        Claim totalLoss = inAdjustment("47300.00");
        totalLoss.markForReview(Set.of(ReviewReason.EARLY_NOTICE));
        totalLoss.pullEvents();
        Claim repair = inAdjustment("8000.00");
        repair.markForReview(Set.of(ReviewReason.ESTIMATE_ABOVE_INSPECTION));

        totalLoss.adjust(new PolicyAssessment.TotalLossIndemnity(Money.of("58400.00")));
        repair.adjust(new PolicyAssessment.RepairIndemnity(Money.of("5500.00")));

        assertThat(totalLoss.status()).isEqualTo(new InAdjustment(Money.of("47300.00")));
        assertThat(totalLoss.pullEvents()).isEmpty();
        assertThat(repair.status()).isEqualTo(new InAdjustment(Money.of("8000.00")));
    }
}
