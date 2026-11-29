// INC-05 after the fix: the app sends the same notice three times, with the key it made before the first attempt.
// The policy context and the roadside partner are fakes: the policy covers the event, and each tow is noted in a list.
import br.com.aurora.claims.adapters.memory.InMemoryClaimRepository;
import br.com.aurora.claims.application.*;
import br.com.aurora.claims.domain.*;
import java.time.*;

var claims = new InMemoryClaimRepository();
var tows = new java.util.ArrayList<ClaimId>();
var clock = Clock.fixed(Instant.parse("2026-11-14T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
var report = new ReportClaim(claims, (number, plate, date) -> PolicyCover.COVERED, (claim, plate) -> tows.add(claim), event -> {}, clock);
var notice = new ReportClaimCommand(new IdempotencyKey("3f6c1b2a-9d4e-4f70-8a15-c2d3e4f5a6b7"), "AUR-2026-000456", "QRS4T56", LocalDate.of(2026, 11, 14), VehicleCondition.NEEDS_TOW);

// the response takes longer than the app's 10 s timeout, so it sends the notice again, twice, with the same key
for (int attempt = 1; attempt <= 3; attempt++) {
    var id = report.report(notice);
    System.out.println("attempt " + attempt + ": claim " + id.value() + ", status = " + claims.find(id).orElseThrow().status());
}
System.out.println("claims for the same event: " + claims.findByPolicy("AUR-2026-000456").size());
System.out.println("tows dispatched: " + tows.size());

// the same key for another notice is refused, instead of guessing which one is right
try {
    report.report(new ReportClaimCommand(notice.key(), "AUR-2026-000456", "QRS4T56", LocalDate.of(2026, 11, 13), VehicleCondition.NEEDS_TOW));
} catch (IdempotencyKeyReused e) {
    System.out.println("another notice, same key: " + e.getMessage());
}
/exit
