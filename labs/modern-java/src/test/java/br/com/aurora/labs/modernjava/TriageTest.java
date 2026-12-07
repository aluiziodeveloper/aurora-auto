package br.com.aurora.labs.modernjava;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.labs.modernjava.Notice.Collision;
import br.com.aurora.labs.modernjava.Notice.Flood;
import br.com.aurora.labs.modernjava.Notice.GlassDamage;
import br.com.aurora.labs.modernjava.Notice.Theft;
import org.junit.jupiter.api.Test;

class TriageTest {

    @Test
    void aCollisionWithSomeoneHurtComesFirst() {
        assertThat(Triage.priorityOf(new Collision(1, true))).isEqualTo(Priority.HIGH);
    }

    @Test
    void aPileUpComesFirstEvenWithNoOneHurt() {
        assertThat(Triage.priorityOf(new Collision(3, false))).isEqualTo(Priority.HIGH);
    }

    @Test
    void anyOtherCollisionWaitsALittle() {
        assertThat(Triage.priorityOf(new Collision(2, false))).isEqualTo(Priority.MEDIUM);
    }

    @Test
    void aCarStillMissingComesFirst() {
        assertThat(Triage.priorityOf(new Theft(false))).isEqualTo(Priority.HIGH);
    }

    @Test
    void aCarFoundAgainCanWait() {
        assertThat(Triage.priorityOf(new Theft(true))).isEqualTo(Priority.LOW);
    }

    @Test
    void glassCanWait() {
        assertThat(Triage.priorityOf(new GlassDamage("windshield"))).isEqualTo(Priority.LOW);
    }

    @Test
    void waterAboveTheSeatsComesFirst() {
        assertThat(Triage.priorityOf(new Flood(60))).isEqualTo(Priority.HIGH);
    }

    @Test
    void waterBelowTheSeatsWaitsALittle() {
        assertThat(Triage.priorityOf(new Flood(20))).isEqualTo(Priority.MEDIUM);
    }
}
