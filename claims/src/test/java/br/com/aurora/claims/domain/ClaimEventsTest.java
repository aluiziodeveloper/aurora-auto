package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.domain.ClaimEvent.ClaimDenied;
import br.com.aurora.claims.domain.ClaimEvent.IndemnityPaid;
import br.com.aurora.claims.domain.ClaimEvent.RepairApproved;
import br.com.aurora.claims.domain.ClaimEvent.TotalLossDeclared;
import br.com.aurora.shared.domain.Money;
import org.junit.jupiter.api.Test;

class ClaimEventsTest {

    private static Claim inAdjustment() {
        Claim claim = TestClaims.reported();
        claim.inspect();
        claim.estimate(Money.of("47300.00"));
        return claim;
    }

    @Test
    void aTotalLossRecordsTheDeclarationAndThenThePayment() {
        Claim claim = inAdjustment();
        claim.proposeTotalLoss(Money.of("58400.00"));
        claim.declareTotalLoss();
        claim.pay();

        assertThat(claim.pullEvents())
                .containsExactly(new TotalLossDeclared(Money.of("58400.00")), new IndemnityPaid(Money.of("58400.00")));
    }

    @Test
    void anApprovedRepairIsRecorded() {
        Claim claim = inAdjustment();
        claim.authorizeRepair(Money.of("5500.00"));

        assertThat(claim.pullEvents()).containsExactly(new RepairApproved(Money.of("5500.00")));
    }

    @Test
    void aDenialIsRecorded() {
        Claim claim = inAdjustment();
        claim.deny();

        assertThat(claim.pullEvents()).containsExactly(new ClaimDenied());
    }

    @Test
    void pullingEmptiesTheEvents() {
        Claim claim = inAdjustment();
        claim.deny();
        claim.pullEvents();

        assertThat(claim.pullEvents()).isEmpty();
    }

    @Test
    void inc04_aRefusedPaymentRecordsNothing() {
        Claim claim = inAdjustment();
        claim.proposeTotalLoss(Money.of("58400.00"));
        claim.declareTotalLoss();
        claim.pay();
        claim.pullEvents();

        assertThatThrownBy(claim::pay).isInstanceOf(IllegalStateException.class);
        assertThat(claim.pullEvents()).isEmpty();
    }
}
