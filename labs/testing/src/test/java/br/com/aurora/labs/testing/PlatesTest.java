package br.com.aurora.labs.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PlatesTest {

    // One run per value: the Mercosul plate, another Mercosul plate, and the old format, still on the streets.
    @ParameterizedTest
    @ValueSource(strings = {"ABC1D23", "BRA2E19", "ABC1234"})
    void aPlateInFormatIsAccepted(String plate) {
        assertThat(Plates.normalize(plate)).isEqualTo(plate);
    }

    // What a person types: lower case, a hyphen, spaces around. Each line is a run: the text, then the plate.
    @ParameterizedTest
    @CsvSource({"abc1d23, ABC1D23", "ABC-1234, ABC1234", "' bra2e19 ', BRA2E19"})
    void whatAPersonTypesBecomesThePlate(String typed, String plate) {
        assertThat(Plates.normalize(typed)).isEqualTo(plate);
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {"ABC12D3", "AB1D234", "ABCD123", "ABC1D2", "   "})
    void aTextOutOfFormatIsRefused(String typed) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Plates.normalize(typed))
                .withMessage("not a plate: " + typed);
    }
}
