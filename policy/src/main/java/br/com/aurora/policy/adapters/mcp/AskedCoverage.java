package br.com.aurora.policy.adapters.mcp;

import br.com.aurora.policy.domain.CoverageType;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The coverage as the catalog offers it: the five coverages of the Aurora, and OTHER for anything else (lesson 08-06).
 * The catalog is the published language of the server, so OTHER stays here, and not in the domain (lesson 10-03).
 */
public enum AskedCoverage {
    COLLISION(CoverageType.COLLISION),
    THEFT(CoverageType.THEFT),
    FIRE(CoverageType.FIRE),
    GLASS(CoverageType.GLASS),
    THIRD_PARTY(CoverageType.THIRD_PARTY),
    OTHER(null);

    private final @Nullable CoverageType type;

    AskedCoverage(@Nullable CoverageType type) {
        this.type = type;
    }

    Optional<CoverageType> type() {
        return Optional.ofNullable(type);
    }
}
