package br.com.aurora.labs.restclient;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ArrivalApiTest {

    static HttpServer partner;

    @LocalServerPort
    int port;

    RestClient api;

    @BeforeAll
    static void startThePartner() throws IOException {
        partner = FakeTowPartner.start();
    }

    @AfterAll
    static void stopThePartner() {
        partner.stop(0);
    }

    @DynamicPropertySource
    static void theAuroraCallsThePartner(DynamicPropertyRegistry registry) {
        registry.add(
                "aurora.tow.base-url",
                () -> "http://localhost:" + partner.getAddress().getPort());
    }

    @BeforeEach
    void callTheAurora() {
        // No exception on a 4xx or a 5xx: the tests read the status and the body.
        api = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {})
                .build();
    }

    @Test
    void theArrivalOfAKnownPlate() {
        ResponseEntity<String> answer =
                api.get().uri("/tow/arrival/ABC1D23").retrieve().toEntity(String.class);

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody()).isEqualTo("{\"plate\":\"ABC1D23\",\"minutes\":35}");
    }

    @Test
    void aPlateThePartnerDoesNotKnowIsAProblemDetail() {
        ResponseEntity<String> answer =
                api.get().uri("/tow/arrival/XYZ9Z99").retrieve().toEntity(String.class);

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(answer.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(answer.getBody())
                .isEqualTo("{\"detail\":\"the tow partner does not know the plate XYZ9Z99\",\"status\":404,"
                        + "\"title\":\"Plate unknown to the tow partner\"}");
    }
}
