package br.com.aurora.assistance.adapters.claims;

import br.com.aurora.assistance.application.RepairEstimates;
import br.com.aurora.assistance.domain.RepairAuthorization;
import br.com.aurora.assistance.domain.RepairEstimate;
import java.math.BigDecimal;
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

    // The estimate as the API answers it: the status by the name of its class (Open, AwaitingAdjuster, Authorized,
    // Superseded).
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
                            statusOf(found.status()),
                            RepairEstimate.Approver.valueOf(found.approver())));
        } catch (HttpClientErrorException.NotFound unknown) {
            return Optional.empty();
        }
    }

    private static RepairEstimate.Status statusOf(String name) {
        return switch (name) {
            case "Open" -> RepairEstimate.Status.OPEN;
            case "AwaitingAdjuster" -> RepairEstimate.Status.AWAITING_ADJUSTER;
            case "Authorized" -> RepairEstimate.Status.AUTHORIZED;
            case "Superseded" -> RepairEstimate.Status.SUPERSEDED;
            default -> throw new IllegalStateException("Unknown estimate status in the claims API: " + name);
        };
    }

    // A conflict is an estimate the adjuster already decided, and a 404 one that no longer exists: the call to the
    // model goes on, and the tool tells the model what the estimate is when it is asked again.
    @Override
    public void awaitAdjuster(UUID id) {
        try {
            api.post()
                    .uri("/repair-estimates/{id}/adjuster-request", id)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.Conflict | HttpClientErrorException.NotFound decidedOrGone) {
            // Nothing to park.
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
