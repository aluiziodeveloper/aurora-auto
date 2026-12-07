package br.com.aurora.labs.restclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class TowClientTest {

    private HttpServer partner;
    private TowClient tow;

    @BeforeEach
    void startThePartner() throws IOException {
        partner = FakeTowPartner.start();
        tow = new TowClient(RestClient.builder()
                .baseUrl("http://localhost:" + partner.getAddress().getPort())
                .build());
    }

    @AfterEach
    void stopThePartner() {
        partner.stop(0);
    }

    @Test
    void theArrivalComesAsADuration() {
        assertThat(tow.arrivalOf("ABC1D23")).isEqualTo(Duration.ofMinutes(35));
    }

    @Test
    void aPlateThePartnerDoesNotKnowIsRefused() {
        assertThatExceptionOfType(PlateUnknown.class)
                .isThrownBy(() -> tow.arrivalOf("XYZ9Z99"))
                .withMessage("the tow partner does not know the plate XYZ9Z99");
    }
}
