package br.com.aurora.claims.legacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.claims.domain.ClaimEvent;
import br.com.aurora.claims.domain.ClaimEvent.IndemnityPaid;
import br.com.aurora.claims.domain.ClaimEvent.TotalLossDeclared;
import br.com.aurora.shared.domain.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ClaimServiceEventsTest {

    private final List<ClaimEvent> published = new ArrayList<>();
    private final ClaimService service = new ClaimService(new InMemoryClaimDao(), published::add);

    private long totalLoss() {
        long id = service.report(
                "AUR-2026-000123",
                "BRA2E19",
                LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 11, 3),
                new BigDecimal("58400.00"),
                new BigDecimal("2500.00"));
        service.process(id, "INSPECT", null);
        service.process(id, "ESTIMATE", new BigDecimal("47300.00"));
        return id;
    }

    @Test
    void eachStepPublishesWhatItDecided() {
        long id = totalLoss();
        service.process(id, "DECIDE", null);
        service.process(id, "PAY", null);

        assertThat(published)
                .containsExactly(new TotalLossDeclared(Money.of("58400.00")), new IndemnityPaid(Money.of("58400.00")));
    }

    @Test
    void inc04_theRetryOfTheBatchPublishesNothing() {
        long id = totalLoss();
        service.process(id, "DECIDE", null);
        service.process(id, "PAY", null);
        published.clear();

        assertThatThrownBy(() -> service.process(id, "PAY", null)).isInstanceOf(IllegalStateException.class);
        assertThat(published).isEmpty();
    }
}
