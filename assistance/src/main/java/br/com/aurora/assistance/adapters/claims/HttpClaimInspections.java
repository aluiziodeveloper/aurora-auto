package br.com.aurora.assistance.adapters.claims;

import br.com.aurora.assistance.application.ClaimInspections;
import br.com.aurora.assistance.domain.InspectionOutcome;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Adapter: asks the claims API to take a claim to inspection, the StartInspection of lesson 05-05 (D82). */
public final class HttpClaimInspections implements ClaimInspections {

    private final RestClient api;

    public HttpClaimInspections(RestClient api) {
        this.api = api;
    }

    @Override
    public InspectionOutcome start(UUID claim) {
        try {
            api.post().uri("/claims/{id}/inspection", claim).retrieve().toBodilessEntity();
            return InspectionOutcome.SCHEDULED;
        } catch (HttpClientErrorException refused) {
            // RN07: a claim past REPORTED does not go to inspection again; the API refuses the step.
            if (refused.getStatusCode().isSameCodeAs(HttpStatus.CONFLICT)) {
                return InspectionOutcome.ALREADY_UNDER_WAY;
            }
            throw refused;
        }
    }
}
