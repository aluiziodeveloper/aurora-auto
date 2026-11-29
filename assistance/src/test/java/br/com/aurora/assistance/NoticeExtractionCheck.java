package br.com.aurora.assistance;

import br.com.aurora.assistance.adapters.springai.ChatClientNoticeExtractor;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;

/**
 * Not part of the build: no Test or IT suffix. Measures the notice extraction on the Ollama of the compose:
 *
 * <pre>./mvnw -q -ntp test -pl assistance -Dtest=NoticeExtractionCheck -Dsurefire.failIfNoSpecifiedTests=false</pre>
 */
@SpringBootTest
class NoticeExtractionCheck {

    private static final Clock TODAY =
            Clock.fixed(java.time.Instant.parse("2026-11-28T15:00:00Z"), java.time.ZoneOffset.UTC);

    record Case(
            String message,
            @Nullable String policyNumber,
            @Nullable String plate,
            @Nullable LocalDate eventDate) {}

    static final List<Case> CASES = List.of(
            new Case(
                    "Bati o carro hoje de manhã num cruzamento. Minha apólice é AUR-2026-000123 e a placa é BRA2E19.",
                    "AUR-2026-000123",
                    "BRA2E19",
                    LocalDate.of(2026, 11, 28)),
            new Case(
                    "Ontem à noite um caminhão bateu na traseira do meu carro, placa BRA2E19. Não lembro o número da apólice.",
                    null,
                    "BRA2E19",
                    LocalDate.of(2026, 11, 27)),
            new Case(
                    "Apólice AUR-2026-000123. Meu carro foi atingido por uma árvore na tempestade.",
                    "AUR-2026-000123",
                    null,
                    null),
            new Case(
                    "Sofri uma colisão no dia 20/11/2026 com o carro ABC1234, apólice AUR-2026-000123.",
                    "AUR-2026-000123",
                    "ABC1234",
                    LocalDate.of(2026, 11, 20)),
            new Case("Quero saber se o meu seguro cobre enchente.", null, null, null),
            new Case(
                    "Bati o carro anteontem. Placa BRA2E19, apólice AUR-2026-000123.",
                    "AUR-2026-000123",
                    "BRA2E19",
                    LocalDate.of(2026, 11, 26)),
            new Case("Meu carro foi roubado. A placa é BRA2E19.", null, "BRA2E19", null),
            new Case(
                    "Batida leve em 3 de novembro, placa BRA2E19, apólice AUR-2026-000456.",
                    "AUR-2026-000456",
                    "BRA2E19",
                    LocalDate.of(2026, 11, 3)));

    @Autowired
    ChatModel ollama;

    // The prompt in application.yaml; another one with
    // -Daurora.assistance.notice-extraction-prompt=classpath:prompts/….
    @Value("${aurora.assistance.notice-extraction-prompt}")
    Resource prompt;

    @Test
    void measure() {
        List<Prompt> prompts = new ArrayList<>();
        // Records each prompt. It must hand over the model's options too: the ChatClient builds every request on
        // getOptions(), and a lambda has none, so the request would reach Ollama without a model.
        ChatModel recording = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                prompts.add(prompt);
                return ollama.call(prompt);
            }

            @Override
            public ChatOptions getOptions() {
                return ollama.getOptions();
            }
        };
        var extractor = new ChatClientNoticeExtractor(ChatClient.builder(recording), new SystemPrompt(prompt, TODAY));
        int right = 0;
        int invented = 0;
        int blank = 0;
        int fields = 0;
        for (Case c : CASES) {
            NoticeDraft draft = extractor.extract(new Question(c.message()));
            String[] verdicts = {
                verdict(c.policyNumber(), draft.policyNumber()),
                verdict(c.plate(), draft.plate()),
                verdict(c.eventDate(), draft.eventDate())
            };
            right += (int) Arrays.stream(verdicts).filter("right"::equals).count();
            invented += (int) Arrays.stream(verdicts).filter("INVENTED"::equals).count();
            blank += (int) Arrays.stream(verdicts).filter("BLANK"::equals).count();
            fields += verdicts.length;
            System.out.printf("%-60.60s | %s | %s%n", c.message(), String.join(" ", verdicts), draft);
        }
        System.out.printf(
                "%s: right %d of %d fields, invented %d, blank %d%n",
                prompt.getFilename(), right, fields, invented, blank);
        Prompt first = prompts.getFirst();
        System.out.printf(
                "--- system%n%s%n--- user%n%s%n",
                first.getSystemMessage().getText(), first.getUserMessage().getText());
    }

    private static String verdict(@Nullable Object expected, @Nullable Object actual) {
        if (Objects.equals(expected, actual)) {
            return "right";
        }
        if ("".equals(actual)) {
            return "BLANK";
        }
        if (expected == null) {
            return "INVENTED";
        }
        return actual == null ? "MISSED" : "WRONG";
    }
}
