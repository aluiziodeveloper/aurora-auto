package br.com.aurora.assistance.adapters.claims;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import br.com.aurora.assistance.domain.NoticeOutcome;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The notice in the claims API of the back office (lesson 05-10), as the notice agent sends it, on a mock server. */
class HttpClaimNoticesTest {

    static final UUID CLAIM = UUID.fromString("7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e");

    final RestClient.Builder builder = RestClient.builder().baseUrl("http://backoffice");
    final MockRestServiceServer api = MockRestServiceServer.bindTo(builder).build();
    final HttpClaimNotices notices = new HttpClaimNotices(builder.build());

    @Test
    void reportsWithTheKeyAndReadsTheClaim() {
        api.expect(requestTo("http://backoffice/claims"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", "notice-1"))
                .andExpect(content().json("""
                        {"policyNumber": "AUR-2026-000123", "plate": "BRA2E19", "eventDate": "2026-12-03",
                         "vehicle": "NEEDS_TOW"}"""))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"id": "%s", "policyNumber": "AUR-2026-000123", "plate": "BRA2E19",
                                 "eventDate": "2026-12-03", "status": "Reported", "amount": null,
                                 "reviewReasons": []}""".formatted(CLAIM)));

        assertThat(notices.report("notice-1", "AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 12, 3), true))
                .isEqualTo(new NoticeOutcome.Reported(CLAIM, true));
    }

    // RN01 and RN10: the two refusals of the API, a 422 each, told apart by the title (lesson 05-10).
    @Test
    void tellsTheRefusalsApart() {
        api.expect(requestTo("http://backoffice/claims"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("""
                                {"title": "Notice refused", "status": 422,
                                 "detail": "The notice was refused: NOT_IN_FORCE", "cover": "NOT_IN_FORCE"}"""));
        api.expect(requestTo("http://backoffice/claims"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("""
                                {"title": "Idempotency key reused", "status": 422,
                                 "detail": "The key notice-1 was used for another notice"}"""));

        assertThat(notices.report("notice-1", "AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 12, 3), false))
                .isEqualTo(new NoticeOutcome.Refused(NoticeOutcome.Reason.NOT_IN_FORCE));
        assertThat(notices.report("notice-1", "AUR-2026-000123", "XYZ9Z99", LocalDate.of(2026, 12, 3), false))
                .isEqualTo(new NoticeOutcome.Refused(NoticeOutcome.Reason.ANOTHER_NOTICE_IN_THIS_CONVERSATION));
    }
}
