package br.com.aurora.claims.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.EstimateStatus.Authorized;
import br.com.aurora.claims.domain.EstimateStatus.AwaitingAdjuster;
import br.com.aurora.claims.domain.EstimateStatus.Open;
import br.com.aurora.claims.domain.EstimateStatus.Superseded;
import br.com.aurora.claims.domain.RepairEstimate;
import br.com.aurora.claims.domain.RepairEstimateId;
import br.com.aurora.shared.domain.Money;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * What every {@link RepairEstimateRepository} promises (lesson 15-09): the in-memory fake and the JPA adapter run the
 * same tests. An estimate that waits for the adjuster comes back waiting, also from another instance.
 */
public abstract class RepairEstimateRepositoryContract {

    private static final ClaimId CLAIM = new ClaimId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    private static final ClaimId OTHER = new ClaimId(UUID.fromString("00000000-0000-0000-0000-000000000002"));

    private RepairEstimateRepository estimates;

    protected abstract RepairEstimateRepository repository();

    @BeforeEach
    void aRepository() {
        estimates = repository();
    }

    private RepairEstimate anEstimate(ClaimId claim, String amount) {
        return RepairEstimate.submit(estimates.nextId(), claim, "Oficina Boa Viagem", Money.of(amount));
    }

    @Test
    void anEstimateComesBackAsItWasSaved() {
        RepairEstimate open = anEstimate(CLAIM, "3200.00");
        RepairEstimate waiting = anEstimate(CLAIM, "7800.00");
        waiting.awaitAdjuster();

        estimates.save(open);
        estimates.save(waiting);

        RepairEstimate found = estimates.find(waiting.id()).orElseThrow();
        assertThat(found.status()).isEqualTo(new AwaitingAdjuster());
        assertThat(found.amount()).isEqualTo(Money.of("7800.00"));
        assertThat(found.claim()).isEqualTo(CLAIM);
        assertThat(found.shop()).isEqualTo("Oficina Boa Viagem");
        assertThat(estimates.find(open.id()).orElseThrow().status()).isEqualTo(new Open());
    }

    @Test
    void aChangeIsSavedOverTheSameEstimate() {
        RepairEstimate estimate = anEstimate(CLAIM, "7800.00");
        estimates.save(estimate);
        estimate.awaitAdjuster();
        estimates.save(estimate);
        estimate.authorize();

        estimates.save(estimate);

        assertThat(estimates.find(estimate.id()).orElseThrow().status()).isEqualTo(new Authorized());
    }

    @Test
    void aRevisionKeepsWhoReplacedWhom() {
        RepairEstimate first = anEstimate(CLAIM, "8000.00");
        first.authorize();
        RepairEstimateId secondId = estimates.nextId();
        RepairEstimate second = first.revise(secondId, Money.of("9400.00"));

        estimates.save(first);
        estimates.save(second);

        assertThat(estimates.find(first.id()).orElseThrow().status()).isEqualTo(new Superseded(secondId));
        assertThat(estimates.find(secondId).orElseThrow().replaces()).contains(first.id());
    }

    @Test
    void findsTheEstimatesOfAClaim() {
        RepairEstimate one = anEstimate(CLAIM, "3200.00");
        RepairEstimate two = anEstimate(CLAIM, "7800.00");
        estimates.save(one);
        estimates.save(two);
        estimates.save(anEstimate(OTHER, "1000.00"));

        assertThat(estimates.findByClaim(CLAIM)).containsExactlyInAnyOrder(one, two);
        assertThat(estimates.find(new RepairEstimateId(UUID.randomUUID()))).isEmpty();
    }
}
