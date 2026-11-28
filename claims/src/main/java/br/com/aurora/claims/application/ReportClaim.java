package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimNotice;
import br.com.aurora.claims.domain.NoticeDeadline;
import br.com.aurora.claims.domain.PolicyCover;
import java.time.Clock;
import java.time.LocalDate;

/** Use case: the insured reports a claim. RN01 and RN06 are the domain's; this class only puts the steps in order. */
public final class ReportClaim {

    private final ClaimRepository claims;
    private final PolicyGateway policies;
    private final ClaimEventPublisher publisher;
    private final Clock clock;

    public ReportClaim(ClaimRepository claims, PolicyGateway policies, ClaimEventPublisher publisher, Clock clock) {
        this.claims = claims;
        this.policies = policies;
        this.publisher = publisher;
        this.clock = clock;
    }

    public ClaimId report(ReportClaimCommand command) {
        PolicyCover cover = policies.coverFor(command.policyNumber(), command.plate(), command.eventDate());
        ClaimNotice notice = new ClaimNotice(
                command.policyNumber(),
                command.plate(),
                command.eventDate(),
                LocalDate.now(clock.withZone(NoticeDeadline.ZONE)));
        Claim claim = Claim.report(claims.nextId(), notice, cover, NoticeDeadline.GENERAL_CONDITIONS);
        claims.save(claim);
        claim.pullEvents().forEach(event -> publisher.publish(new PublishedEvent(claim.id(), event, clock.instant())));
        return claim.id();
    }
}
