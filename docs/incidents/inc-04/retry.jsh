// INC-04 after module 05: the night batch retried, now through the use cases.
// The policy context is a fake: the car of 58,400.00 is a total loss for an estimate of 47,300.00.
import br.com.aurora.claims.adapters.memory.InMemoryClaimRepository;
import br.com.aurora.claims.application.*;
import br.com.aurora.claims.domain.*;
import br.com.aurora.shared.domain.Money;
import java.time.*;

var claims = new InMemoryClaimRepository();
var published = new java.util.ArrayList<PublishedEvent>();
var clock = Clock.fixed(Instant.parse("2026-11-03T12:00:00Z"), ZoneId.of("America/Sao_Paulo"));
PolicyAssessments policy = (number, date, estimate) -> new PolicyAssessment.TotalLossIndemnity(Money.of("58400.00"));

var report = new ReportClaim(claims, (number, plate, date) -> PolicyCover.COVERED, (claim, plate) -> {}, published::add, clock);
var id = report.report(new ReportClaimCommand(new IdempotencyKey("inc-04"), "AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 11, 2), VehicleCondition.DRIVABLE));
new StartInspection(claims, (claim, plate) -> {}).start(id);
var adjust = new AdjustClaim(claims, policy, published::add, clock);
var pay = new PayIndemnity(claims, published::add, clock);

// night batch, first run
adjust.adjust(id, Money.of("47300.00"));
System.out.println("1st run:  paid " + pay.pay(id).amount() + ", status = " + claims.find(id).orElseThrow().status());

// the batch times out and runs again over the same claim
try {
    pay.pay(id);
} catch (IllegalStateException e) {
    System.out.println("retry:    PAY refused: " + e.getMessage());
}
System.out.println("retry:    status = " + claims.find(id).orElseThrow().status());
System.out.println("events:   " + published.stream().map(e -> e.event().getClass().getSimpleName()).toList());
/exit
