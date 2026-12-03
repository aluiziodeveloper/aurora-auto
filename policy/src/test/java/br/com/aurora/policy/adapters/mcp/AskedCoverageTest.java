package br.com.aurora.policy.adapters.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.policy.domain.CoverageType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The catalog and the domain are two languages, and AskedCoverage translates between them by the symbol, never by the
 * name: renaming a coverage in the domain changes neither the catalog nor the translation (INC-11, lesson 11-03).
 */
class AskedCoverageTest {

    @ParameterizedTest
    @EnumSource(CoverageType.class)
    void everyCoverageOfTheDomainHasItsPlaceInTheCatalog(CoverageType type) {
        assertThat(AskedCoverage.of(type).type()).contains(type);
    }
}
