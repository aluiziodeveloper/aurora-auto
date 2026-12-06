package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.ReportClaimByConversation;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import com.sun.net.httpserver.HttpServer;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.tracing.test.autoconfigure.AutoConfigureTracing;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * INC-16 (lesson 16-03): a turn of the assistance is one trace. The notice of the policyholder, the tool that reports
 * it and the call to the claims API of the back office are spans of the same trace, and the trace goes to the back
 * office in the traceparent header, so the request that waits there is found from the conversation. And what the
 * policyholder wrote stays out of every span (RNF03).
 */
@SpringBootTest
@AutoConfigureTracing
class TurnTraceTest {

    static final String CLAIM = "7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e";
    static final String MESSAGE =
            "Bateram no meu carro em 03/12/2026. Apólice AUR-2026-000123, placa BRA2E19. Ele anda.";

    static final HttpServer BACK_OFFICE;
    static final List<String> TRACEPARENTS = new CopyOnWriteArrayList<>();

    static {
        try {
            BACK_OFFICE = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        BACK_OFFICE.createContext("/claims", exchange -> {
            TRACEPARENTS.add(String.valueOf(exchange.getRequestHeaders().getFirst("traceparent")));
            byte[] body = ("{\"id\":\"" + CLAIM + "\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(201, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        BACK_OFFICE.start();
    }

    @DynamicPropertySource
    static void backOffice(DynamicPropertyRegistry registry) {
        registry.add(
                "aurora.assistance.claims-api-url",
                () -> "http://localhost:" + BACK_OFFICE.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        BACK_OFFICE.stop(0);
    }

    static ScriptedChatModel model = ScriptedChatModel.of(text("Aviso registrado."));

    @TestConfiguration
    static class Traced {

        @Bean
        @Primary
        ChatModel scriptedModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    return model.call(prompt);
                }

                @Override
                public ChatOptions getOptions() {
                    return model.getOptions();
                }
            };
        }

        // The spans in memory, in place of the collector of lesson 16-04.
        @Bean
        InMemorySpanExporter spans() {
            return InMemorySpanExporter.create();
        }
    }

    @Autowired
    ReportClaimByConversation noticeAgent;

    @Autowired
    InMemorySpanExporter spans;

    @Autowired
    SdkTracerProvider tracer;

    @BeforeEach
    void aNoticeInOneTurn() {
        model = ScriptedChatModel.of(
                toolCall(
                        "reportClaim",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"plate\": \"PLACA-1\", \"eventDate\":"
                                + " \"03/12/2026\", \"vehicle\": \"DRIVABLE\"}"),
                text("Aviso registrado."));
        spans.reset();
        TRACEPARENTS.clear();
    }

    @Test
    void theTurnTheToolAndTheCallToTheBackOfficeAreOneTrace() {
        noticeAgent.answer(ConversationId.newOne(), new Question(MESSAGE));

        List<SpanData> finished = finished();
        SpanData turn = named(finished, "spring_ai chat_client");
        SpanData tool = named(finished, "execute_tool reportClaim");
        SpanData post = named(finished, "http post");
        assertThat(turn.getParentSpanContext().isValid()).isFalse();
        assertThat(List.of(tool, post)).extracting(SpanData::getTraceId).containsOnly(turn.getTraceId());
        // The call to the back office is a child of the tool that made it.
        assertThat(post.getParentSpanId()).isEqualTo(tool.getSpanId());
        assertThat(TRACEPARENTS).singleElement().asString().contains(turn.getTraceId());
    }

    // RNF03: neither the message, nor the plate, nor the arguments of a tool reach an attribute or an event of a span.
    // The arguments carry the policy number the policyholder wrote; Spring AI puts them in the span of the tool only
    // with spring.ai.tools.observations.include-content, which the Aurora keeps off.
    @Test
    void theSpansCarryNothingThePolicyholderWrote() {
        noticeAgent.answer(ConversationId.newOne(), new Question(MESSAGE));

        List<SpanData> finished = finished();
        assertThat(finished).isNotEmpty();
        for (SpanData span : finished) {
            String recorded = span.getAttributes() + " " + span.getEvents();
            assertThat(recorded).as(span.getName()).doesNotContain("BRA2E19", "Bateram", "AUR-2026-000123");
        }
    }

    private List<SpanData> finished() {
        tracer.forceFlush().join(5, TimeUnit.SECONDS);
        return spans.getFinishedSpanItems();
    }

    private static SpanData named(List<SpanData> spans, String name) {
        return spans.stream()
                .filter(s -> s.getName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no span " + name + " in "
                        + spans.stream().map(SpanData::getName).toList()));
    }
}
