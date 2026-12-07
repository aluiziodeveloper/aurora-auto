package br.com.aurora.partnergateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import br.com.aurora.settings.MissingSettingsException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;

/** Lesson 18-07: in production, where each partner is comes from the environment, as for the other applications (18-03). */
class ProductionProfileTest {

    @Test
    void inProductionTheAddressOfEachPartnerComesFromTheEnvironment() {
        SpringApplication application = new SpringApplication(PartnerGatewayApplication.class);
        application.setAdditionalProfiles("prod");

        Throwable failure = catchThrowable(() -> application.run().close());

        assertThat(failure).as("the failure of the start").isInstanceOf(MissingSettingsException.class);
        assertThat(((MissingSettingsException) failure).variables())
                .containsExactly("AURORA_REPAIR_SHOP_URL", "AURORA_TOW_URL");
    }
}
