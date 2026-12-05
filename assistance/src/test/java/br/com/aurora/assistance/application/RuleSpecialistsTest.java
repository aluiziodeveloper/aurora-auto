package br.com.aurora.assistance.application;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.ClaimCase;
import br.com.aurora.assistance.domain.ClaimPart;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The two specialists that are rules, behind the same door as the agents (lesson 15-04; D112). */
class RuleSpecialistsTest {

    static ClaimCase claim(String vehicle, Set<String> reasons) {
        return new ClaimCase(
                UUID.fromString("00000000-0000-0000-0000-000000000321"),
                "AUR-2026-000321",
                "RIO4F27",
                LocalDate.parse("2026-12-04"),
                vehicle,
                "TotalLoss",
                new BigDecimal("58400.00"),
                reasons);
    }

    @Test
    void fraudIsTheSignalsOfRn16AndNoModel() {
        var fraud = new ReviewReasonsSpecialist();

        var signal = fraud.analyze(claim("NEEDS_TOW", Set.of("EARLY_NOTICE")), List.of());
        var none = fraud.analyze(claim("NEEDS_TOW", Set.of()), List.of());

        assertThat(fraud.part()).isEqualTo(ClaimPart.FRAUD);
        assertThat(signal.facts()).containsEntry("reviewReasons", "EARLY_NOTICE");
        assertThat(signal.summary()).isEqualTo("Sinais da RN16: EARLY_NOTICE. Quem decide é o regulador.");
        assertThat(none.facts()).containsEntry("reviewReasons", "");
        assertThat(none.summary()).isEqualTo("Nenhum sinal da RN16 neste sinistro.");
    }

    @Test
    void assistanceIsWhatTheInsuredSaidAboutTheCar() {
        var assistance = new VehicleConditionSpecialist();

        var tow = assistance.analyze(claim("NEEDS_TOW", Set.of()), List.of());
        var drivable = assistance.analyze(claim("DRIVABLE", Set.of()), List.of());

        assertThat(assistance.part()).isEqualTo(ClaimPart.ASSISTANCE);
        assertThat(tow.facts()).containsEntry("vehicle", "NEEDS_TOW");
        assertThat(tow.summary()).isEqualTo("O carro não anda: o aviso pediu o guincho.");
        assertThat(drivable.summary()).isEqualTo("O carro anda: o aviso não pediu guincho.");
    }
}
