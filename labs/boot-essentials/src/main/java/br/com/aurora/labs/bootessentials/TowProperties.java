package br.com.aurora.labs.bootessentials;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** How to reach the tow partner, read from aurora.tow.* in the configuration. The key is optional in dev. */
@ConfigurationProperties("aurora.tow")
public record TowProperties(
        URI baseUrl, Duration timeout, @Nullable String apiKey) {

    /**
     * A placeholder with no value is bound as its own text, and the start goes on: the key would be sent as
     * "Bearer ${AURORA_TOW_API_KEY}". Refused here, so the start stops.
     */
    public TowProperties {
        if (apiKey != null && apiKey.startsWith("${")) {
            throw new IllegalArgumentException("aurora.tow.api-key is not set: " + apiKey);
        }
    }

    /** The header the partner asks for, when there is a key to send. */
    public Optional<String> authorization() {
        return apiKey == null || apiKey.isBlank() ? Optional.empty() : Optional.of("Bearer " + apiKey);
    }
}
