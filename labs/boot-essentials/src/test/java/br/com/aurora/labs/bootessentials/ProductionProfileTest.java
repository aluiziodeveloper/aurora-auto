package br.com.aurora.labs.bootessentials;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatException;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "AURORA_TOW_API_KEY=prod-key")
@ActiveProfiles("prod")
class ProductionProfileTest {

    @Autowired
    TowProperties tow;

    @Test
    void theProfileChangesOnlyWhatItDeclares() {
        assertThat(tow.baseUrl()).isEqualTo(URI.create("http://tow:8091"));
        assertThat(tow.timeout()).isEqualTo(Duration.ofSeconds(2));
    }

    @Test
    void theKeyComesFromTheEnvironment() {
        assertThat(tow.authorization()).contains("Bearer prod-key");
    }

    @Test
    void withoutTheKeyInTheEnvironmentTheApplicationDoesNotStart() {
        SpringApplicationBuilder production =
                new SpringApplicationBuilder(BootEssentialsApplication.class).profiles("prod");

        assertThatException()
                .isThrownBy(() -> production.run().close())
                .havingRootCause()
                .withMessage("aurora.tow.api-key is not set: ${AURORA_TOW_API_KEY}");
    }
}
