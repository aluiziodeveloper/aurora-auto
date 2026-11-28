package br.com.aurora.claims.legacy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** The paths of the service that mutation testing found without a test: repair, denial, ids and saving. */
class ClaimServiceStepsTest {

    /** Counts the saves: the in-memory map hands out the same object, so a missing save would go unnoticed. */
    private static final class CountingDao extends InMemoryClaimDao {
        int saves;

        @Override
        public void save(ClaimRecord claim) {
            saves++;
            super.save(claim);
        }
    }

    private final CountingDao dao = new CountingDao();
    private final ClaimService service = new ClaimService(dao);

    private long reported(String plate) {
        return service.report(
                "AUR-2026-000123",
                plate,
                LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 11, 3),
                new BigDecimal("58400.00"),
                new BigDecimal("2500.00"));
    }

    private long inAdjustment(String estimate) {
        long id = reported("BRA2E19");
        service.process(id, "INSPECT", null);
        service.process(id, "ESTIMATE", new BigDecimal(estimate));
        return id;
    }

    @Test
    void twoReportedClaimsGetTheirOwnIds() {
        long first = reported("BRA2E19");
        long second = reported("RIO4F21");

        assertThat(first).isNotEqualTo(second);
        assertThat(service.find(first).getNotice().plate()).isEqualTo("BRA2E19");
        assertThat(service.find(second).getNotice().plate()).isEqualTo("RIO4F21");
    }

    @Test
    void anAuthorizedRepairIsStartedAndFinished() {
        long id = inAdjustment("8000.00");
        service.process(id, "DECIDE", null);
        service.process(id, "START_REPAIR", null);
        service.process(id, "FINISH_REPAIR", null);

        assertThat(service.find(id).getStatus()).isEqualTo(ClaimStatus.COMPLETED);
    }

    @Test
    void aClaimInAdjustmentIsDenied() {
        long id = inAdjustment("8000.00");
        service.process(id, "DENY", null);

        assertThat(service.find(id).getStatus()).isEqualTo(ClaimStatus.DENIED);
    }

    @Test
    void everyStepIsSaved() {
        long id = inAdjustment("8000.00");
        service.process(id, "DECIDE", null);

        // one save for the report and one for each of the three steps
        assertThat(dao.saves).isEqualTo(4);
    }
}
