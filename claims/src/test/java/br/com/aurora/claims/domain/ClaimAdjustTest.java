package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.domain.ClaimEvent.TotalLossDeclared;
import br.com.aurora.claims.domain.ClaimStatus.Denied;
import br.com.aurora.claims.domain.ClaimStatus.InAdjustment;
import br.com.aurora.claims.domain.ClaimStatus.RepairAuthorized;
import br.com.aurora.claims.domain.ClaimStatus.TotalLoss;
import br.com.aurora.claims.domain.ClaimStatus.TotalLossProposed;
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

    // RN02 (lesson 15-10): the assessment of the policy proposes the total loss; the declaration is a person's.
    @Test
    void rn02_aTotalLossAssessmentProposesTheTotalLoss() {
        Claim claim = inAdjustment("47300.00");
        claim.pullEvents();

        claim.adjust(new PolicyAssessment.TotalLossIndemnity(Money.of("58400.00")));

        assertThat(claim.status()).isEqualTo(new TotalLossProposed(Money.of("58400.00")));
        assertThat(claim.pullEvents()).isEmpty();
    }

    @Test
    void rn02_theAdjusterDeclaresTheProposedTotalLossOnce() {
        Claim claim = inAdjustment("47300.00");
        claim.adjust(new PolicyAssessment.TotalLossIndemnity(Money.of("58400.00")));
        claim.pullEvents();

        claim.declareTotalLoss();

        assertThat(claim.status()).isEqualTo(new TotalLoss(Money.of("58400.00")));
        assertThat(claim.pullEvents()).containsExactly(new TotalLossDeclared(Money.of("58400.00")));
        assertThatThrownBy(claim::declareTotalLoss)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim TotalLoss cannot be declared a total loss");
    }

    // INC-15: the money left before anyone decided. A proposed total loss is not paid.
    @Test
    void rn02_aProposedTotalLossIsNotPaid() {
        Claim claim = inAdjustment("47300.00");
        claim.adjust(new PolicyAssessment.TotalLossIndemnity(Money.of("58400.00")));

        assertThatThrownBy(claim::pay)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim TotalLossProposed cannot be paid");
    }

    @Test
    void onlyAProposedTotalLossIsDeclared() {
        Claim claim = inAdjustment("47300.00");

        assertThatThrownBy(claim::declareTotalLoss)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim InAdjustment cannot be declared a total loss");
        assertThat(claim.status()).isEqualTo(new InAdjustment(Money.of("47300.00")));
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
