package br.com.aurora.assistance.adapters.claims;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.aurora.assistance.domain.RepairAuthorization;
import br.com.aurora.assistance.domain.RepairEstimate;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The claims API of the back office, as the assistant reads it: the answers of lesson 08-10, on a mock server. */
class HttpRepairEstimatesTest {

    static final UUID ID = UUID.fromString("00000000-0000-0000-0000-0000000078e0");

    final RestClient.Builder builder = RestClient.builder().baseUrl("http://backoffice");
    final MockRestServiceServer api = MockRestServiceServer.bindTo(builder).build();
    final HttpRepairEstimates estimates = new HttpRepairEstimates(builder.build());

    @Test
    void readsTheAmountAndWhoAuthorizes() {
        api.expect(requestTo("http://backoffice/repair-estimates/" + ID))
                .andRespond(withSuccess("""
                        {"id": "%s", "claim": "00000000-0000-0000-0000-000000000001", "shop": "Oficina Central",
                         "amount": 7800.00, "status": "Open", "approver": "ADJUSTER"}""".formatted(ID), MediaType.APPLICATION_JSON));

        assertThat(estimates.find(ID))
                .contains(RepairEstimate.open(ID, new BigDecimal("7800.00"), RepairEstimate.Approver.ADJUSTER));
    }

    @Test
    void anEstimateTheApiDoesNotKnowIsNone() {
        api.expect(requestTo("http://backoffice/repair-estimates/" + ID)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(estimates.find(ID)).isEmpty();
    }

    @Test
    void authorizesAndTellsAConflictApart() {
        api.expect(requestTo("http://backoffice/repair-estimates/" + ID + "/authorization"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        api.expect(requestTo("http://backoffice/repair-estimates/" + ID + "/authorization"))
                .andRespond(withStatus(HttpStatus.CONFLICT));
        api.expect(requestTo("http://backoffice/repair-estimates/" + ID + "/authorization"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(estimates.authorize(ID)).isEqualTo(RepairAuthorization.Status.AUTHORIZED);
        assertThat(estimates.authorize(ID)).isEqualTo(RepairAuthorization.Status.NOT_OPEN);
        assertThat(estimates.authorize(ID)).isEqualTo(RepairAuthorization.Status.UNKNOWN_ESTIMATE);
    }

    // RN02 (lesson 15-09): the estimate the assistant parked for the adjuster, and the request that parks it.
    @Test
    void readsAnEstimateThatWaitsForTheAdjuster() {
        api.expect(requestTo("http://backoffice/repair-estimates/" + ID))
                .andRespond(withSuccess("""
                        {"id": "%s", "claim": "00000000-0000-0000-0000-000000000001", "shop": "Oficina Central",
                         "amount": 7800.00, "status": "AwaitingAdjuster", "approver": "ADJUSTER"}""".formatted(ID), MediaType.APPLICATION_JSON));

        assertThat(estimates.find(ID).orElseThrow().status()).isEqualTo(RepairEstimate.Status.AWAITING_ADJUSTER);
    }

    @Test
    void asksTheAdjusterToDecide() {
        api.expect(requestTo("http://backoffice/repair-estimates/" + ID + "/adjuster-request"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        estimates.awaitAdjuster(ID);

        api.verify();
    }
}
