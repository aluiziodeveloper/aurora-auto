package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import br.com.aurora.claims.domain.EstimateStatus.Authorized;
import br.com.aurora.claims.domain.EstimateStatus.Open;
import br.com.aurora.claims.domain.EstimateStatus.Superseded;
import br.com.aurora.shared.domain.Money;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RepairEstimateTest {

    private static final ClaimId CLAIM = new ClaimId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private static final RepairEstimateId FIRST =
            new RepairEstimateId(UUID.fromString("00000000-0000-0000-0000-0000000000e1"));
    private static final RepairEstimateId SECOND =
            new RepairEstimateId(UUID.fromString("00000000-0000-0000-0000-0000000000e2"));
    private static final RepairEstimateId THIRD =
            new RepairEstimateId(UUID.fromString("00000000-0000-0000-0000-0000000000e3"));

    private static RepairEstimate anEstimateOf(String amount) {
        return RepairEstimate.submit(FIRST, CLAIM, "Oficina Boa Viagem", Money.of(amount));
    }

    @Test
    void rn11_beforeTheAuthorizationTheShopChangesTheSameEstimate() {
        RepairEstimate estimate = anEstimateOf("8000.00");

        RepairEstimate open = estimate.revise(SECOND, Money.of("8600.00"));

        assertThat(open).isSameAs(estimate);
        assertThat(open.amount()).isEqualTo(Money.of("8600.00"));
        assertThat(open.status()).isEqualTo(new Open());
        assertThat(open.pullEvents()).isEmpty();
    }

    @Test
    void rn11_afterTheAuthorizationAChangeCreatesANewEstimateAndTheAuthorizedOneStaysAsItWas() {
        RepairEstimate authorized = anEstimateOf("8000.00");
        authorized.authorize();

        RepairEstimate replacement = authorized.revise(SECOND, Money.of("9400.00"));

        assertThat(authorized.amount()).isEqualTo(Money.of("8000.00"));
        assertThat(authorized.status()).isEqualTo(new Superseded(SECOND));
        assertThat(replacement.id()).isEqualTo(SECOND);
        assertThat(replacement.amount()).isEqualTo(Money.of("9400.00"));
        assertThat(replacement.status()).isEqualTo(new Open());
        assertThat(replacement.replaces()).contains(FIRST);
        assertThat(replacement.claim()).isEqualTo(CLAIM);
        assertThat(authorized.pullEvents()).containsExactly(new ClaimEvent.EstimateReplaced(FIRST, SECOND));
    }

    @Test
    void rn11_aSupersededEstimateIsNotRevisedAgain() {
        RepairEstimate authorized = anEstimateOf("8000.00");
        authorized.authorize();
        authorized.revise(SECOND, Money.of("9400.00"));

        assertThatIllegalStateException()
                .isThrownBy(() -> authorized.revise(THIRD, Money.of("9900.00")))
                .withMessage("This estimate was superseded; revise the estimate " + SECOND.value());
    }

    @Test
    void anEstimateIsAuthorizedOnlyWhileOpen() {
        RepairEstimate authorized = anEstimateOf("8000.00");
        authorized.authorize();

        assertThatIllegalStateException()
                .isThrownBy(authorized::authorize)
                .withMessage("Only an open estimate can be authorized");
        assertThat(authorized.status()).isEqualTo(new Authorized());
    }
}
