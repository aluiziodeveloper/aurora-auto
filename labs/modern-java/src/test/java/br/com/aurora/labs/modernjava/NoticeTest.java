package br.com.aurora.labs.modernjava;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import br.com.aurora.labs.modernjava.Notice.Collision;
import br.com.aurora.labs.modernjava.Notice.Theft;
import org.junit.jupiter.api.Test;

class NoticeTest {

    @Test
    void twoNoticesWithTheSameValuesAreEqual() {
        assertThat(new Collision(2, false)).isEqualTo(new Collision(2, false));
        assertThat(new Collision(2, false)).hasSameHashCodeAs(new Collision(2, false));
    }

    @Test
    void theFieldsAreReadByTheirAccessors() {
        Collision collision = new Collision(3, true);

        assertThat(collision.vehicles()).isEqualTo(3);
        assertThat(collision.injured()).isTrue();
    }

    @Test
    void theToStringShowsTheNameAndTheFields() {
        assertThat(new Theft(false)).hasToString("Theft[recovered=false]");
    }

    @Test
    void aCollisionHasAtLeastOneVehicle() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Collision(0, false))
                .withMessage("a collision has at least one vehicle, not 0");
    }
}
