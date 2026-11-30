package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.domain.Coverage;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The coverage the insured asked about, as the schema of checkCoverage offers it: the five coverages of the Aurora, and
 * OTHER for anything else. Without OTHER, the model put "flood" into FIRE (lesson 08-06). The schema is the published
 * language of the tool, so the value OTHER stays here, and not in the domain.
 */
public enum AskedCoverage {
    COLLISION(Coverage.COLLISION),
    THEFT(Coverage.THEFT),
    FIRE(Coverage.FIRE),
    GLASS(Coverage.GLASS),
    THIRD_PARTY(Coverage.THIRD_PARTY),
    OTHER(null);

    private final @Nullable Coverage coverage;

    AskedCoverage(@Nullable Coverage coverage) {
        this.coverage = coverage;
    }

    public Optional<Coverage> coverage() {
        return Optional.ofNullable(coverage);
    }
}
