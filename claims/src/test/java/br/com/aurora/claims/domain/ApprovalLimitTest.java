package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.domain.ApprovalLimit.Approver;
import br.com.aurora.shared.domain.Money;
import org.junit.jupiter.api.Test;

class ApprovalLimitTest {

    @Test
    void rn02_upToTheLimitTheAuthorizationNeedsNoPerson() {
        assertThat(ApprovalLimit.AURORA.approverOf(Money.of("5000.00"))).isEqualTo(Approver.AUTOMATIC);
    }

    @Test
    void rn02_aboveTheLimitAnAdjusterDecides() {
        assertThat(ApprovalLimit.AURORA.approverOf(Money.of("5000.01"))).isEqualTo(Approver.ADJUSTER);
    }
}
