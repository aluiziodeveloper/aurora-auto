package br.com.aurora.assistance.adapters.claims;

import br.com.aurora.assistance.application.RepairEstimates;
import br.com.aurora.assistance.domain.RepairAuthorization;
import br.com.aurora.assistance.domain.RepairEstimate;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Adapter and anticorruption layer: asks the claims API and translates its answer to the assistant's words. */
public final class HttpRepairEstimates implements RepairEstimates {

    private final RestClient api;

    public HttpRepairEstimates(RestClient api) {
        this.api = api;
    }

    // The estimate as the API answers it: the status by the name of its class (Open, Authorized, Superseded).
    record ApiEstimate(UUID id, BigDecimal amount, String status, String approver) {}

    @Override
    public Optional<RepairEstimate> find(UUID id) {
        try {
            ApiEstimate estimate =
                    api.get().uri("/repair-estimates/{id}", id).retrieve().body(ApiEstimate.class);
            return Optional.ofNullable(estimate)
                    .map(found -> new RepairEstimate(
                            found.id(),
                            found.amount(),
                            RepairEstimate.Status.valueOf(found.status().toUpperCase(Locale.ROOT)),
                            RepairEstimate.Approver.valueOf(found.approver())));
        } catch (HttpClientErrorException.NotFound unknown) {
            return Optional.empty();
        }
    }

    @Override
    public RepairAuthorization.Status authorize(UUID id) {
        try {
            api.post()
                    .uri("/repair-estimates/{id}/authorization", id)
                    .retrieve()
                    .toBodilessEntity();
            return RepairAuthorization.Status.AUTHORIZED;
        } catch (HttpClientErrorException refused) {
            if (refused.getStatusCode().isSameCodeAs(HttpStatus.CONFLICT)) {
                return RepairAuthorization.Status.NOT_OPEN;
            }
            if (refused.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)) {
                return RepairAuthorization.Status.UNKNOWN_ESTIMATE;
            }
            throw refused;
        }
    }
}
