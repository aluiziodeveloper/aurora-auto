package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import br.com.aurora.settings.MissingSettingsException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;

/**
 * Lesson 18-03: in production, no address has a default. The defaults of application.yaml are the dev container and
 * the compose; with the prod profile and none of them given, the assistance names every one before it starts.
 */
class ProductionProfileTest {

    @Test
    void inProductionEveryAddressComesFromTheEnvironment() {
        SpringApplication application = new SpringApplication(AssistanceApplication.class);
        application.setAdditionalProfiles("prod");

        Throwable failure = catchThrowable(() -> application.run().close());

        assertThat(failure).as("the failure of the start").isInstanceOf(MissingSettingsException.class);
        assertThat(((MissingSettingsException) failure).variables())
                .contains(
                        "AURORA_OLLAMA_URL",
                        "AURORA_STANDBY_OLLAMA_URL",
                        "AURORA_POLICY_MCP_URL",
                        "AURORA_CLAIMS_MCP_URL",
                        "AURORA_INSPECTION_MCP_URL",
                        "AURORA_REPAIR_SHOP_MCP_URL",
                        "AURORA_TOW_MCP_URL",
                        "AURORA_DATABASE_URL",
                        "AURORA_DATABASE_USERNAME",
                        "AURORA_DATABASE_PASSWORD",
                        "AURORA_REPAIR_SHOP_A2A_URL",
                        "AURORA_CLAIMS_API_URL");
    }
}
