package br.com.aurora.labs.finalcheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Exercise 2: an immutable record, an Optional, and a note that may be missing. */
class ReportTest {

    @Test
    void theReportKeepsItsOwnCopyOfTheDamages() {
        List<Damage> damages = new ArrayList<>(List.of(new Damage.Glass(false)));
        Report report = new Report("ABC1D23", damages, null);

        damages.add(new Damage.Theft());

        assertThat(report.damages()).containsExactly(new Damage.Glass(false));
    }

    @Test
    void theWorstDamageIsTheMostSevere() {
        Report report = new Report("ABC1D23", List.of(new Damage.Glass(true), new Damage.Theft()), null);

        assertThat(report.worst()).contains(new Damage.Theft());
    }

    @Test
    void aReportWithNoDamageHasNoWorst() {
        assertThat(new Report("ABC1D23", List.of(), null).worst()).isEmpty();
    }

    @Test
    void aReportWithoutANoteSaysSo() {
        assertThat(new Report("ABC1D23", List.of(), null).noteOrNone()).isEqualTo("no note");
        assertThat(new Report("ABC1D23", List.of(), "rear door").noteOrNone()).isEqualTo("rear door");
    }
}
