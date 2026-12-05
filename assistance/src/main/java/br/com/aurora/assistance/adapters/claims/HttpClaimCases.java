package br.com.aurora.assistance.adapters.claims;

import br.com.aurora.assistance.application.ClaimCases;
import br.com.aurora.assistance.domain.ClaimCase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Adapter: reads a claim from the claims API of the back office, for the coordinator (lesson 15-03). */
public final class HttpClaimCases implements ClaimCases {

    private final RestClient api;

    public HttpClaimCases(RestClient api) {
        this.api = api;
    }

    // The claim as the API answers it (ClaimView): the status by the name of its class, the reasons by name.
    record ApiClaim(
            UUID id,
            String policyNumber,
            String plate,
            LocalDate eventDate,
            String vehicle,
            String status,
            @Nullable BigDecimal amount,
            Set<String> reviewReasons) {}

    @Override
    public Optional<ClaimCase> find(UUID id) {
        try {
            ApiClaim claim = api.get().uri("/claims/{id}", id).retrieve().body(ApiClaim.class);
            return Optional.ofNullable(claim)
                    .map(found -> new ClaimCase(
                            found.id(),
                            found.policyNumber(),
                            found.plate(),
                            found.eventDate(),
                            found.vehicle(),
                            found.status(),
                            found.amount(),
                            found.reviewReasons()));
        } catch (HttpClientErrorException.NotFound unknown) {
            return Optional.empty();
        }
    }
}
