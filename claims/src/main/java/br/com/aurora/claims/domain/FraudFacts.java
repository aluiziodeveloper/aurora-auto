package br.com.aurora.claims.domain;

import br.com.aurora.shared.domain.Money;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What the fraud signals look at, gathered by the use case: the start of the coverage, the dates of the notice, the
 * events of the earlier claims of the same policy, and the two estimates, when they exist.
 */
public record FraudFacts(
        LocalDate coverageStart,
        LocalDate eventDate,
        LocalDate reportedOn,
        List<LocalDate> earlierEventsOfThePolicy,
        @Nullable Money inspectionEstimate,
        @Nullable Money shopEstimate) {

    public FraudFacts {
        earlierEventsOfThePolicy = List.copyOf(earlierEventsOfThePolicy);
    }
}
