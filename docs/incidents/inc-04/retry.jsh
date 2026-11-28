// INC-04 after the fix: the same night batch as lesson 04-01, now through the Claim aggregate.
import br.com.aurora.claims.legacy.*;
import java.math.BigDecimal;
import java.time.LocalDate;

var published = new java.util.ArrayList<Object>();
var service = new ClaimService(new InMemoryClaimDao(), published::add);
long id = service.report("AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 3), new BigDecimal("58400.00"), new BigDecimal("2500.00"));
service.process(id, "INSPECT", null);
service.process(id, "ESTIMATE", new BigDecimal("47300.00"));

// night batch, first run
service.process(id, "DECIDE", null);
service.process(id, "PAY", null);
System.out.println("1st run:  status = " + service.find(id).getStatus() + ", paid = " + service.totalPaid(id));

// the batch times out and runs again over the same claim
for (String action : new String[] {"DECIDE", "PAY"}) {
    try {
        service.process(id, action, null);
    } catch (IllegalStateException e) {
        System.out.println("retry:    " + action + " refused: " + e.getMessage());
    }
}
System.out.println("retry:    status = " + service.find(id).getStatus() + ", paid = " + service.totalPaid(id));
System.out.println("events:   " + published);
/exit
