package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.domain.ClaimStatus.Completed;
import br.com.aurora.claims.domain.ClaimStatus.Denied;
import br.com.aurora.claims.domain.ClaimStatus.InAdjustment;
import br.com.aurora.claims.domain.ClaimStatus.Indemnified;
import br.com.aurora.claims.domain.ClaimStatus.Reported;
import br.com.aurora.shared.domain.Money;
import org.junit.jupiter.api.Test;

class ClaimTest {

    private static Claim inAdjustment() {
        Claim claim = TestClaims.reported();
        claim.inspect();
        claim.estimate(Money.of("47300.00"));
        return claim;
    }

    @Test
    void aReportedClaimStartsAsReported() {
        assertThat(TestClaims.reported().status()).isEqualTo(new Reported());
    }

    @Test
    void anEstimateKeepsTheRepairAmount() {
        assertThat(inAdjustment().status()).isEqualTo(new InAdjustment(Money.of("47300.00")));
    }

    @Test
    void aRepairGoesAllTheWayToCompleted() {
        Claim claim = inAdjustment();

        claim.authorizeRepair(Money.of("5500.00"));
        claim.startRepair();
        claim.finishRepair();

        assertThat(claim.status()).isEqualTo(new Completed(Money.of("5500.00")));
    }

    @Test
    void aTotalLossIsPaidOnceAndBecomesIndemnified() {
        Claim claim = inAdjustment();
        claim.proposeTotalLoss(Money.of("58400.00"));
        claim.declareTotalLoss();

        Money paid = claim.pay();

        assertThat(paid).isEqualTo(Money.of("58400.00"));
        assertThat(claim.status()).isEqualTo(new Indemnified(Money.of("58400.00")));
    }

    @Test
    void inc04_anIndemnifiedClaimCannotBePaidAgain() {
        Claim claim = inAdjustment();
        claim.proposeTotalLoss(Money.of("58400.00"));
        claim.declareTotalLoss();
        claim.pay();

        assertThatThrownBy(claim::pay)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim Indemnified cannot be paid");
        assertThat(claim.status()).isEqualTo(new Indemnified(Money.of("58400.00")));
    }

    @Test
    void inc04_anIndemnifiedClaimCannotBeDecidedAgain() {
        Claim claim = inAdjustment();
        claim.proposeTotalLoss(Money.of("58400.00"));
        claim.declareTotalLoss();
        claim.pay();

        assertThatThrownBy(claim::declareTotalLoss)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim Indemnified cannot be declared a total loss");
    }

    @Test
    void aClaimIsNotEstimatedBeforeTheInspection() {
        Claim claim = TestClaims.reported();

        assertThatThrownBy(() -> claim.estimate(Money.of("8000.00")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim Reported cannot receive an estimate");
        assertThat(claim.status()).isEqualTo(new Reported());
    }

    @Test
    void onlyAClaimInAdjustmentIsDenied() {
        Claim claim = inAdjustment();
        claim.deny();

        assertThat(claim.status()).isEqualTo(new Denied());
        assertThatThrownBy(() -> TestClaims.reported().deny())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim Reported cannot be denied");
    }

    @Test
    void aRepairIsNotPaidAsATotalLoss() {
        Claim claim = inAdjustment();
        claim.authorizeRepair(Money.of("5500.00"));

        assertThatThrownBy(claim::pay)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("a claim RepairAuthorized cannot be paid");
    }
}
