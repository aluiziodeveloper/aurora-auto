package br.com.aurora.claims.application;

import br.com.aurora.claims.domain.Claim;
import br.com.aurora.claims.domain.ClaimId;
import br.com.aurora.claims.domain.ClaimNotice;
import br.com.aurora.claims.domain.NoticeDeadline;
import br.com.aurora.claims.domain.PolicyCover;
import br.com.aurora.claims.domain.VehicleCondition;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

/** Use case: the insured reports a claim. RN01 and RN06 are the domain's; this class only puts the steps in order. */
public final class ReportClaim {

    private final ClaimRepository claims;
    private final PolicyGateway policies;
    private final RoadsideAssistance roadside;
    private final ClaimEventPublisher publisher;
    private final Clock clock;

    public ReportClaim(
            ClaimRepository claims,
            PolicyGateway policies,
            RoadsideAssistance roadside,
            ClaimEventPublisher publisher,
            Clock clock) {
        this.claims = claims;
        this.policies = policies;
        this.roadside = roadside;
        this.publisher = publisher;
        this.clock = clock;
    }

    public ClaimId report(ReportClaimCommand command) {
        ClaimNotice notice = noticeOf(command);
        Optional<Claim> earlier = claims.findByIdempotencyKey(command.key());
        if (earlier.isPresent()) {
            return repeated(earlier.get(), notice);
        }
        PolicyCover cover = policies.coverFor(command.policyNumber(), command.plate(), command.eventDate());
        Claim claim = Claim.report(claims.nextId(), notice, cover, NoticeDeadline.GENERAL_CONDITIONS);
        try {
            claims.save(claim);
        } catch (DuplicateIdempotencyKey raced) {
            // Another attempt with the same key saved first, between the lookup and this save: it is a repetition.
            return repeated(claims.findByIdempotencyKey(command.key()).orElseThrow(() -> raced), notice);
        }
        if (notice.vehicle() == VehicleCondition.NEEDS_TOW) {
            roadside.dispatchTow(claim.id(), notice.plate());
        }
        publisher.publishPulledFrom(claim, clock.instant());
        return claim.id();
    }

    /** RN10: another attempt of the same notice gets the same claim, and nothing happens again. */
    private static ClaimId repeated(Claim earlier, ClaimNotice notice) {
        if (!earlier.notice().sameRequestAs(notice)) {
            throw new IdempotencyKeyReused(notice.key());
        }
        return earlier.id();
    }

    private ClaimNotice noticeOf(ReportClaimCommand command) {
        return new ClaimNotice(
                command.key(),
                command.policyNumber(),
                command.plate(),
                command.eventDate(),
                command.vehicle(),
                LocalDate.now(clock.withZone(NoticeDeadline.ZONE)));
    }
}
