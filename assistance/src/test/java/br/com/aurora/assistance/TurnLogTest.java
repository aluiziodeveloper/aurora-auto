package br.com.aurora.assistance;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.adapters.springai.AuditedToolCalls;
import br.com.aurora.assistance.adapters.springai.ScriptedChatModel;
import br.com.aurora.assistance.application.ReportClaimByConversation;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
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
 * INC-16 (lesson 16-06): a tool call leaves a line in the log when it starts, not only when it ends, with the
 * conversation and the trace in the line. While the back office holds the notice, the line is already there; the trace
 * of the turn only reaches Tempo when the turn ends (lesson 16-05). And the line carries the names of the tools and
 * how they ended, never what the policyholder wrote (RNF03).
 */
@SpringBootTest(properties = "logging.level.br.com.aurora.assistance.adapters.springai.AuditedToolCalls=INFO")
@AutoConfigureTracing
class TurnLogTest {

    static final String MESSAGE =
            "Bateram no meu carro em 03/12/2026. Apólice AUR-2026-000123, placa BRA2E19. Ele anda.";

    static final HttpServer BACK_OFFICE;
    static final ListAppender<ILoggingEvent> LINES = new ListAppender<>();
    // What the log had when the notice reached the back office.
    static final List<String> LOGGED_BEFORE_THE_NOTICE = new CopyOnWriteArrayList<>();

    static {
        try {
            BACK_OFFICE = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        BACK_OFFICE.createContext("/claims", exchange -> {
            LINES.list.forEach(line -> LOGGED_BEFORE_THE_NOTICE.add(line.getFormattedMessage()));
            byte[] body = "{\"id\":\"7c1e4b2a-9d3f-4e8a-b5c6-1f2a3b4c5d6e\"}".getBytes(StandardCharsets.UTF_8);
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
    static class Scripted {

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
    }

    @Autowired
    ReportClaimByConversation noticeAgent;

    @BeforeEach
    void aNoticeInOneTurn() {
        model = ScriptedChatModel.of(
                toolCall(
                        "reportClaim",
                        "{\"policyNumber\": \"AUR-2026-000123\", \"plate\": \"BRA2E19\", \"eventDate\":"
                                + " \"03/12/2026\", \"vehicle\": \"DRIVABLE\"}"),
                text("Aviso registrado."));
        LINES.list.clear();
        LOGGED_BEFORE_THE_NOTICE.clear();
        LINES.start();
        logger().addAppender(LINES);
    }

    @AfterEach
    void detach() {
        logger().detachAppender(LINES);
    }

    @Test
    void theStartOfTheToolIsInTheLogWhileTheBackOfficeHoldsTheNotice() {
        noticeAgent.answer(ConversationId.newOne(), new Question(MESSAGE));

        assertThat(LOGGED_BEFORE_THE_NOTICE).singleElement().asString().contains("started", "reportClaim");
        assertThat(LINES.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .last()
                .asString()
                .contains("ended", "reportClaim", "ANSWERED");
    }

    @Test
    void eachLineCarriesTheConversationAndTheTrace() {
        ConversationId conversation = ConversationId.newOne();

        noticeAgent.answer(conversation, new Question(MESSAGE));

        assertThat(LINES.list).hasSize(2).allSatisfy(line -> {
            assertThat(line.getMDCPropertyMap()).containsEntry("conversation", conversation.value());
            assertThat(line.getMDCPropertyMap().get("traceId")).matches("[0-9a-f]{32}");
        });
        assertThat(LINES.list)
                .extracting(line -> line.getMDCPropertyMap().get("traceId"))
                .containsOnly(LINES.list.getFirst().getMDCPropertyMap().get("traceId"));
    }

    // RNF03: the arguments of reportClaim carry the policy number and the plate; the line carries neither.
    @Test
    void theLinesCarryNothingThePolicyholderWrote() {
        noticeAgent.answer(ConversationId.newOne(), new Question(MESSAGE));

        assertThat(LINES.list)
                .isNotEmpty()
                .allSatisfy(line -> assertThat(line.getFormattedMessage() + " " + line.getMDCPropertyMap() + " "
                                + line.getKeyValuePairs())
                        .doesNotContain("AUR-2026-000123", "BRA2E19", "Bateram"));
    }

    private static Logger logger() {
        return (Logger) LoggerFactory.getLogger(AuditedToolCalls.class);
    }
}
