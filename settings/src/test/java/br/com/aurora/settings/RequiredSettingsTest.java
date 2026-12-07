package br.com.aurora.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;

/**
 * Lesson 18-03: a setting with no default in the configuration comes from the environment. All of the missing ones are
 * named in one failure, before the application starts, and not one at a time, at the first bean that reads one.
 */
class RequiredSettingsTest {

    @Test
    void everyMissingSettingIsNamedInOneFailure() {
        MissingSettingsException failure = failureOf();

        assertThat(failure.variables()).containsExactly("TEST_ISSUER", "TEST_SECRET");
    }

    @Test
    void anEmptySettingIsMissingToo() {
        MissingSettingsException failure = failureOf("--TEST_ISSUER=", "--TEST_SECRET=a-secret");

        assertThat(failure.variables()).containsExactly("TEST_ISSUER");
    }

    // A key given directly, here on the command line, needs no variable: what is checked is the value that wins.
    @Test
    void withEverySettingGivenTheApplicationStarts() {
        try (ConfigurableApplicationContext context =
                start("--TEST_ISSUER=http://issuer", "--aurora.test.secret=a-secret")) {
            assertThat(context.getEnvironment().getProperty("aurora.test.url")).isEqualTo("http://localhost:1");
        }
    }

    @Test
    void theFailureSaysWhatToSetAndWhere() {
        MissingSettingsException failure = failureOf();

        FailureAnalysis analysis = Objects.requireNonNull(new MissingSettingsFailureAnalyzer().analyze(failure));

        assertThat(analysis.getDescription())
                .contains("TEST_ISSUER", "aurora.test.issuer", "TEST_SECRET", "aurora.test.secret")
                .doesNotContain("TEST_URL");
        assertThat(analysis.getAction()).contains("environment");
    }

    private static MissingSettingsException failureOf(String... args) {
        Throwable failure = catchThrowable(() -> start(args).close());

        assertThat(failure).as("the failure of the start").isInstanceOf(MissingSettingsException.class);
        return (MissingSettingsException) failure;
    }

    private static ConfigurableApplicationContext start(String... args) {
        SpringApplication application = new SpringApplication(Nothing.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        return application.run(Stream.concat(Stream.of("--spring.config.name=settings-test"), Stream.of(args))
                .toArray(String[]::new));
    }

    @Configuration(proxyBeanMethods = false)
    static class Nothing {}
}
