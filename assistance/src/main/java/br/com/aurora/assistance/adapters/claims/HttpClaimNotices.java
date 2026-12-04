package br.com.aurora.assistance.adapters.claims;

import br.com.aurora.assistance.application.ClaimNotices;
import br.com.aurora.assistance.domain.NoticeOutcome;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Adapter and anticorruption layer: reports the notice in the claims API and translates its answer (lesson 05-10). */
public final class HttpClaimNotices implements ClaimNotices {

    private final RestClient api;

    public HttpClaimNotices(RestClient api) {
        this.api = api;
    }

    record ApiNotice(String policyNumber, String plate, String eventDate, String vehicle) {}

    // Only the id: the rest of the claim is the claims context's.
    record ApiClaim(UUID id) {}

    // The ProblemDetail of a refusal: the title tells the two refusals of a notice apart, and RN01 says the cover.
    record ApiProblem(@Nullable String title, @Nullable String cover) {}

    @Override
    public NoticeOutcome report(String key, String policyNumber, String plate, LocalDate eventDate, boolean needsTow) {
        try {
            ApiClaim claim = api.post()
                    .uri("/claims")
                    .header("Idempotency-Key", key)
                    .body(new ApiNotice(policyNumber, plate, eventDate.toString(), needsTow ? "NEEDS_TOW" : "DRIVABLE"))
                    .retrieve()
                    .body(ApiClaim.class);
            // The use case asks for the tow of a car that does not run, once per notice (RN10).
            return new NoticeOutcome.Reported(Objects.requireNonNull(claim).id(), needsTow);
        } catch (HttpClientErrorException refused) {
            if (!refused.getStatusCode().isSameCodeAs(HttpStatus.UNPROCESSABLE_CONTENT)) {
                throw refused;
            }
            ApiProblem problem = Objects.requireNonNull(refused.getResponseBodyAs(ApiProblem.class));
            if ("Idempotency key reused".equals(problem.title())) {
                return new NoticeOutcome.Refused(NoticeOutcome.Reason.ANOTHER_NOTICE_IN_THIS_CONVERSATION);
            }
            return new NoticeOutcome.Refused(NoticeOutcome.Reason.valueOf(Objects.requireNonNull(problem.cover())));
        }
    }
}
