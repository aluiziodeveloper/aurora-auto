package br.com.aurora.labs.bootessentials;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class TowPropertiesTest {

    @Autowired
    TowProperties tow;

    @Test
    void theDefaultsComeFromTheApplicationYaml() {
        assertThat(tow.baseUrl()).isEqualTo(URI.create("http://localhost:8091"));
        assertThat(tow.timeout()).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    void withNoKeyThereIsNoKey() {
        assertThat(tow.apiKey()).isNull();
    }

    @Test
    void withNoKeyNoAuthorizationIsSent() {
        assertThat(tow.authorization()).isEmpty();
    }

    @Test
    void withAKeyTheAuthorizationCarriesIt() {
        TowProperties withKey = new TowProperties(tow.baseUrl(), tow.timeout(), "tow-key");

        assertThat(withKey.authorization()).contains("Bearer tow-key");
    }
}
