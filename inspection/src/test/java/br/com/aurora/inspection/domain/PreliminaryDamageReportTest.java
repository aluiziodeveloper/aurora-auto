package br.com.aurora.inspection.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Set;
import org.junit.jupiter.api.Test;

class PreliminaryDamageReportTest {

    @Test
    void aDamageHasACauseAnAreaAndASeverity() {
        var report = new PreliminaryDamageReport(
                DamageCause.COLLISION, Set.of(VehicleArea.FRONT), Severity.MODERATE, "Para-choque dianteiro amassado.");

        assertThat(report.damaged()).isTrue();
    }

    @Test
    void aPhotoWithoutDamageHasNoAreaAndNoSeverity() {
        assertThat(new PreliminaryDamageReport(DamageCause.NONE, Set.of(), Severity.NONE, "Sem avaria visível.")
                        .damaged())
                .isFalse();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PreliminaryDamageReport(
                        DamageCause.NONE, Set.of(VehicleArea.WHEELS), Severity.NONE, "Sem avaria visível."))
                .withMessage("a report without damage has no area and no severity");
    }

    @Test
    void aDamageWithoutAnAreaOrASeverityIsNotAReport() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PreliminaryDamageReport(
                        DamageCause.COLLISION, Set.of(), Severity.MODERATE, "Para-choque amassado."))
                .withMessage("a damage has at least one area and a severity");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PreliminaryDamageReport(
                        DamageCause.COLLISION, Set.of(VehicleArea.FRONT), Severity.NONE, "Para-choque amassado."))
                .withMessage("a damage has at least one area and a severity");
    }

    @Test
    void theDescriptionIsRequired() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PreliminaryDamageReport(DamageCause.NONE, Set.of(), Severity.NONE, " "))
                .withMessage("the report has no description");
    }

    @Test
    void theWholeVehicleTakesInEveryOtherArea() {
        // qwen3-vl:4b-instruct listed the whole vehicle and six areas besides for a burnt car (lesson 06-09).
        var report = new PreliminaryDamageReport(
                DamageCause.FIRE,
                Set.of(VehicleArea.WHOLE_VEHICLE, VehicleArea.FRONT, VehicleArea.WHEELS),
                Severity.SEVERE,
                "Veículo queimado por inteiro.");

        assertThat(report.areas()).containsExactly(VehicleArea.WHOLE_VEHICLE);
    }
}
