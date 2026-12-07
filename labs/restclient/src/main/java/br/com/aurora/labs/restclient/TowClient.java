package br.com.aurora.labs.restclient;

import java.time.Duration;
import java.util.Objects;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Asks the tow partner when it gets to a car. */
public final class TowClient {

    private final RestClient partner;

    public TowClient(RestClient partner) {
        this.partner = partner;
    }

    // What the partner answers: {"minutes": 35}.
    record Eta(int minutes) {}

    public Duration arrivalOf(String plate) {
        try {
            Eta eta = partner.get().uri("/eta/{plate}", plate).retrieve().body(Eta.class);
            return Duration.ofMinutes(Objects.requireNonNull(eta).minutes());
        } catch (HttpClientErrorException.NotFound unknown) {
            throw new PlateUnknown(plate);
        }
    }
}
