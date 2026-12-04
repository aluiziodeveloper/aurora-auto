package br.com.aurora.inspection.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.domain.DamageCause;
import br.com.aurora.inspection.domain.InspectionId;
import br.com.aurora.inspection.domain.PreliminaryDamageReport;
import br.com.aurora.inspection.domain.Severity;
import br.com.aurora.inspection.domain.VehicleArea;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DraftDamageReportTest {

    private static final UUID CLAIM = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final DamagePhoto PHOTO = new DamagePhoto(new byte[] {(byte) 0xFF, (byte) 0xD8}, "image/jpeg");
    private static final PreliminaryDamageReport REPORT = new PreliminaryDamageReport(
            DamageCause.COLLISION, Set.of(VehicleArea.FRONT), Severity.MODERATE, "Para-choque dianteiro amassado.");

    private final InMemoryInspectionRepository inspections = new InMemoryInspectionRepository();
    private final InspectionId inspection =
            new ScheduleInspection(inspections).schedule(CLAIM, "AUR-2026-000123", "BRA2E19");

    @Test
    void theReportGoesToTheInspectionForAPersonToReview() {
        var draft = new DraftDamageReport(inspections, photo -> Optional.of(REPORT));

        assertThat(draft.draft(inspection, PHOTO)).contains(REPORT);
        var kept = inspections.find(inspection).orElseThrow();
        assertThat(kept.preliminaryReports()).containsExactly(REPORT);
        // A preliminary report never completes the inspection: the inspector does, with the estimate.
        assertThat(kept.damageEstimate()).isEmpty();
    }

    @Test
    void aPhotoTheModelCouldNotReadLeavesTheInspectionAsItWas() {
        var draft = new DraftDamageReport(inspections, photo -> Optional.empty());

        assertThat(draft.draft(inspection, PHOTO)).isEmpty();
        assertThat(inspections.find(inspection).orElseThrow().preliminaryReports())
                .isEmpty();
    }

    @Test
    void onlyJpegAndPngPhotos() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new DamagePhoto(new byte[] {1}, "application/pdf"))
                .withMessage("only JPEG and PNG photos: application/pdf");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new DamagePhoto(new byte[0], "image/jpeg"))
                .withMessage("the photo is empty");
    }
}
