package br.com.aurora.claims.legacy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Golden master of the legacy indemnity calculation: every case below runs through {@code calculateIndemnity}, and the
 * output must match the approved file line by line. A difference is either a regression or an intended change; an
 * intended change is approved by copying the received file over the approved one, and the diff goes into the PR.
 */
class IndemnityGoldenMasterTest {

    private static final Path APPROVED = Path.of("src/test/resources/golden/indemnity.approved.txt");
    private static final Path RECEIVED = Path.of("target/golden/indemnity.received.txt");

    private static final List<String> STATUSES = List.of("IN_ADJUSTMENT", "DENIED");
    private static final List<String> REFERENCE_VALUES = List.of("20000.00", "58400.00", "64990.00", "125000.00");
    private static final List<String> DEDUCTIBLES = Arrays.asList(null, "0.00", "1500.00", "2500.00", "5000.00");
    private static final List<Integer> ESTIMATE_PERCENTS = List.of(0, 1, 5, 10, 25, 50, 74, 75, 76, 90, 100, 150);
    private static final int RANDOM_CASES = 500;
    private static final long SEED = 20261128L;
    private static final ClaimNotice NOTICE =
            new ClaimNotice("AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 3));

    @Test
    void everyCaseMatchesTheApprovedOutput() throws IOException {
        List<String> received = run();
        Files.createDirectories(RECEIVED.getParent());
        Files.write(RECEIVED, received);

        assertThat(APPROVED)
                .as("no approved output yet; review %s and approve it with: cp %s %s", RECEIVED, RECEIVED, APPROVED)
                .exists();
        List<String> approved = Files.readAllLines(APPROVED);
        assertThat(differences(approved, received))
                .as("lines that differ from %s (%d approved, %d received)", APPROVED, approved.size(), received.size())
                .isEmpty();
    }

    /** Only the lines that changed, with their number: a regression shows where, not the whole file. */
    private static List<String> differences(List<String> approved, List<String> received) {
        List<String> differences = new ArrayList<>();
        for (int i = 0; i < Math.max(approved.size(), received.size()); i++) {
            String before = i < approved.size() ? approved.get(i) : "(missing)";
            String after = i < received.size() ? received.get(i) : "(missing)";
            if (!before.equals(after)) {
                differences.add("line " + (i + 1) + ": " + before + "  =>  " + after);
            }
        }
        return differences;
    }

    private static List<String> run() {
        ClaimService service = new ClaimService(new InMemoryClaimDao());
        List<String> lines = new ArrayList<>();
        for (String[] c : cases()) {
            ClaimRecord claim = new ClaimRecord(
                    0, NOTICE, new IndemnityTerms(new BigDecimal(c[1]), c[2] == null ? null : new BigDecimal(c[2])));
            claim.inspect();
            claim.estimate(new BigDecimal(c[3]));
            if (ClaimStatus.valueOf(c[0]) == ClaimStatus.DENIED) {
                claim.deny();
            }
            BigDecimal indemnity = service.calculateIndemnity(claim);
            lines.add(String.format(
                    "%s reference=%s deductible=%s estimate=%s -> %s %s",
                    c[0], c[1], c[2], c[3], claim.getLossType(), indemnity));
        }
        return lines;
    }

    /** The grid of borders first, then random cases from a fixed seed: the same cases on every run. */
    private static List<String[]> cases() {
        List<String[]> cases = new ArrayList<>();
        for (String status : STATUSES) {
            for (String reference : REFERENCE_VALUES) {
                for (String deductible : DEDUCTIBLES) {
                    for (int percent : ESTIMATE_PERCENTS) {
                        BigDecimal estimate = new BigDecimal(reference)
                                .multiply(BigDecimal.valueOf(percent))
                                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_EVEN);
                        cases.add(new String[] {status, reference, deductible, estimate.toPlainString()});
                    }
                }
            }
        }
        Random random = new Random(SEED);
        for (int i = 0; i < RANDOM_CASES; i++) {
            BigDecimal reference = BigDecimal.valueOf(1_000_000 + random.nextInt(19_000_000), 2);
            String deductible = DEDUCTIBLES.get(random.nextInt(DEDUCTIBLES.size()));
            BigDecimal estimate =
                    BigDecimal.valueOf(random.nextInt(reference.unscaledValue().intValueExact() * 3 / 2), 2);
            cases.add(new String[] {"IN_ADJUSTMENT", reference.toPlainString(), deductible, estimate.toPlainString()});
        }
        return cases;
    }
}
