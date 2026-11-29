package br.com.aurora.claims.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** RN10: the borders of the key, found by PIT in lesson 05-11. */
class IdempotencyKeyTest {

    @ParameterizedTest
    @ValueSource(ints = {1, 36, 64})
    void rn10_aKeyHasOneTo64Characters(int length) {
        assertThat(new IdempotencyKey("k".repeat(length)).value()).hasSize(length);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", " key", "key "})
    void rn10_anyOtherKeyIsRefused(String value) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new IdempotencyKey(value))
                .withMessage("An idempotency key has 1 to 64 characters and no blanks around them");
    }

    @Test
    void rn10_aKeyOf65CharactersIsRefused() {
        assertThatIllegalArgumentException().isThrownBy(() -> new IdempotencyKey("k".repeat(65)));
    }
}
