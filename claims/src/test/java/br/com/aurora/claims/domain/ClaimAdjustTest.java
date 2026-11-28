package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.domain.ClaimStatus.Denied;
import br.com.aurora.claims.domain.ClaimStatus.RepairAuthorized;
import br.com.aurora.claims.domain.ClaimStatus.TotalLoss;
import br.com.aurora.shared.domain.Money;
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
                .hasMessage("a claim Reported cannot be denied");
    }
}
