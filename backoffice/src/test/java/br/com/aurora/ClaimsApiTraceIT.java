package br.com.aurora;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.domain.AdjustmentFactor;
import br.com.aurora.policy.domain.Coverage;
import br.com.aurora.policy.domain.CoveragePeriod;
import br.com.aurora.policy.domain.CoverageType;
import br.com.aurora.policy.domain.Coverages;
import br.com.aurora.policy.domain.Deductible;
import br.com.aurora.policy.domain.LicensePlate;
import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import br.com.aurora.shared.domain.Money;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * INC-16 (lesson 16-03): the back office continues the trace of the assistance. A notice that comes with a traceparent
 * is a span of that trace, child of the span that sent it, so the request that waits here is found from the
 * conversation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTracing
@Testcontainers
class ClaimsApiTraceIT {

    // The trace and the span of the call of the assistance, as the traceparent header carries them (W3C).
    static final String TRACE = "4bf92f3577b34da6a3ce929d0e0e4736";
    static final String CALLER = "00f067aa0ba902b7";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("pgvector/pgvector:0.8.7-pg18-trixie");

    @TestConfiguration
    static class Traced {

        @Bean
        InMemorySpanExporter spans() {
            return InMemorySpanExporter.create();
        }
    }

    @Autowired
    MockMvcTester api;

    @Autowired
    InMemoryPolicyRepository policies;

    @Autowired
    InMemorySpanExporter spans;

    @Autowired
    SdkTracerProvider tracer;

    @Test
    void aNoticeThatComesWithATraceparentIsASpanOfThatTrace() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        policies.save(new Policy(
                PolicyNumber.parse("AUR-2026-000123"),
                LicensePlate.parse("BRA2E19"),
                new CoveragePeriod(yesterday.minusMonths(6), yesterday.plusMonths(6)),
                AdjustmentFactor.of("1.00"),
                Coverages.of(List.of(new Coverage(CoverageType.COLLISION, new Deductible(Money.of("2500.00")))))));

        assertThat(api.post()
                        .uri("/claims")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .header("traceparent", "00-" + TRACE + "-" + CALLER + "-01")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"policyNumber": "AUR-2026-000123", "plate": "BRA2E19", "eventDate": "%s", \
                                "vehicle": "DRIVABLE"}""".formatted(yesterday)))
                .hasStatus(HttpStatus.CREATED);

        tracer.forceFlush().join(5, TimeUnit.SECONDS);
        List<SpanData> finished = spans.getFinishedSpanItems();
        SpanData request = finished.stream()
                .filter(s -> s.getName().equals("http post /claims"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no span of the request in "
                        + finished.stream().map(SpanData::getName).toList()));
        assertThat(request.getTraceId()).isEqualTo(TRACE);
        assertThat(request.getParentSpanId()).isEqualTo(CALLER);
    }
}
