package br.com.aurora.assistance.adapters.claims;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import br.com.aurora.assistance.domain.InspectionOutcome;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The inspection in the claims API of the back office (lesson 05-10), as the notice agent asks for it. */
class HttpClaimInspectionsTest {

    static final UUID CLAIM = UUID.fromString("7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e");

    final RestClient.Builder builder = RestClient.builder().baseUrl("http://backoffice");
    final MockRestServiceServer api = MockRestServiceServer.bindTo(builder).build();
    final HttpClaimInspections inspections = new HttpClaimInspections(builder.build());

    // RN07: a reported claim goes to inspection once; the second time the API refuses the step with a 409.
    @Test
    void startsTheInspectionAndTellsARepeatedOneApart() {
        api.expect(requestTo("http://backoffice/claims/" + CLAIM + "/inspection"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.ACCEPTED));
        api.expect(requestTo("http://backoffice/claims/" + CLAIM + "/inspection"))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        assertThat(inspections.start(CLAIM)).isEqualTo(InspectionOutcome.SCHEDULED);
        assertThat(inspections.start(CLAIM)).isEqualTo(InspectionOutcome.ALREADY_UNDER_WAY);
    }
}
