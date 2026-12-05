package br.com.aurora.assistance.adapters.claims;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.aurora.assistance.domain.ClaimCase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The claims API of the back office, as the coordinator reads a claim: the ClaimView of lesson 05-10. */
class HttpClaimCasesTest {

    static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000321");

    final RestClient.Builder builder = RestClient.builder().baseUrl("http://backoffice");
    final MockRestServiceServer api = MockRestServiceServer.bindTo(builder).build();
    final HttpClaimCases claims = new HttpClaimCases(builder.build());

    @Test
    void readsTheStatusTheAmountAndTheReviewReasons() {
        api.expect(requestTo("http://backoffice/claims/" + ID))
                .andRespond(withSuccess("""
                        {"id": "%s", "policyNumber": "AUR-2026-000321", "plate": "RIO4F27",
                         "eventDate": "2026-12-04", "vehicle": "NEEDS_TOW", "status": "TotalLoss", "amount": 58400.00,
                         "reviewReasons": ["EARLY_NOTICE"]}""".formatted(ID), MediaType.APPLICATION_JSON));

        assertThat(claims.find(ID))
                .contains(new ClaimCase(
                        ID,
                        "AUR-2026-000321",
                        "RIO4F27",
                        LocalDate.parse("2026-12-04"),
                        "NEEDS_TOW",
                        "TotalLoss",
                        new BigDecimal("58400.00"),
                        Set.of("EARLY_NOTICE")));
    }

    @Test
    void aClaimWithNoAmountYet() {
        api.expect(requestTo("http://backoffice/claims/" + ID))
                .andRespond(withSuccess("""
                        {"id": "%s", "policyNumber": "AUR-2026-000321", "plate": "RIO4F27",
                         "eventDate": "2026-12-04", "vehicle": "NEEDS_TOW", "status": "InInspection", "amount": null,
                         "reviewReasons": []}""".formatted(ID), MediaType.APPLICATION_JSON));

        assertThat(claims.find(ID)).hasValueSatisfying(claim -> {
            assertThat(claim.status()).isEqualTo("InInspection");
            assertThat(claim.amount()).isNull();
        });
    }

    @Test
    void aClaimTheApiDoesNotKnowIsNone() {
        api.expect(requestTo("http://backoffice/claims/" + ID)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(claims.find(ID)).isEmpty();
    }
}
