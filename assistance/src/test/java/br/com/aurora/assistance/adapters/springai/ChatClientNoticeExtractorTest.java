package br.com.aurora.assistance.adapters.springai;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.failure;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.assistance.application.AssistantModelUnavailable;
import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;
import com.openai.errors.OpenAIIoException;
import java.net.ConnectException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.io.ClassPathResource;

class ChatClientNoticeExtractorTest {

    private static final SystemPrompt PROMPT = new SystemPrompt(
            new ClassPathResource("prompts/notice-extraction-v1.st"),
            Clock.fixed(Instant.parse("2026-11-28T15:00:00Z"), ZoneOffset.UTC));

    private static final Question MESSAGE =
            new Question("Ontem um caminhão bateu na traseira do meu carro, placa bra-2e19, apólice aur 2026 000123.");

    private final List<Prompt> prompts = new ArrayList<>();

    // The model answers with each JSON in turn, one per call, and repeats the last one.
    private NoticeDraft extract(String... answers) {
        return extract(MESSAGE, answers);
    }

    private NoticeDraft extract(Question message, String... answers) {
        ChatModel model = prompt -> {
            prompts.add(prompt);
            String json = answers[Math.min(prompts.size(), answers.length) - 1];
            return new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
        };
        return new ChatClientNoticeExtractor(ChatClient.builder(model), PROMPT).extract(message);
    }

    // The same failure the assistant model translates (lesson 06-12).
    @Test
    void theOpenAiApiOutOfReachIsUnavailable() {
        var outOfReach = ScriptedChatModel.of(
                failure(new OpenAIIoException("Request failed", new ConnectException("Connection refused"))));

        assertThatThrownBy(() -> new ChatClientNoticeExtractor(ChatClient.builder(outOfReach), PROMPT).extract(MESSAGE))
                .isInstanceOf(AssistantModelUnavailable.class)
                .hasCauseInstanceOf(OpenAIIoException.class);
    }

    @Test
    void turnsTheJsonIntoADraft() {
        NoticeDraft draft = extract("""
                {"policyNumber": "AUR-2026-000123", "plate": "BRA2E19", "eventDate": "2026-11-27"}""");

        assertThat(draft).isEqualTo(new NoticeDraft("AUR-2026-000123", "BRA2E19", LocalDate.of(2026, 11, 27)));
    }

    @Test
    void keepsTheFieldsTheModelLeftNull() {
        NoticeDraft draft = extract("""
                {"policyNumber": null, "plate": "BRA2E19", "eventDate": "2026-11-27"}""");

        assertThat(draft.policyNumber()).isNull();
    }

    @Test
    void aBlankFieldIsAFieldNobodySaid() {
        // qwen3:8b answered "plate": "" to a message without a plate (lesson 06-07).
        NoticeDraft draft = extract("""
                {"policyNumber": "AUR-2026-000123", "plate": "", "eventDate": null}""");

        assertThat(draft.plate()).isNull();
    }

    @Test
    void asksForJsonInTheSystemPromptAndSendsTheMessageAsIs() {
        extract("""
                {"policyNumber": null, "plate": null, "eventDate": null}""");

        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getSystemMessage().getText()).startsWith(PROMPT.render());
        assertThat(prompt.getUserMessage().getText()).startsWith(MESSAGE.text());
    }

    @Test
    void asksAgainWhenTheAnswerBreaksTheSchema() {
        NoticeDraft draft = extract("""
                {"policyNumber": null, "plate": "bra-2e19", "eventDate": "2026-11-27"}""", """
                {"policyNumber": null, "plate": "BRA2E19", "eventDate": "2026-11-27"}""");

        assertThat(draft.plate()).isEqualTo("BRA2E19");
        assertThat(prompts).hasSize(2);
        // The second attempt carries the validation error back to the model.
        assertThat(prompts.get(1).getUserMessage().getText())
                .contains("Output JSON validation failed because of: does not match the regex pattern");
    }

    @Test
    void aFieldThatNeverFitsTheSchemaIsDropped() {
        // The first call and 3 more attempts; after the last one, validateSchema() logs a warning and hands over the
        // answer as it came (lesson 06-08).
        NoticeDraft draft = extract("""
                {"policyNumber": null, "plate": "bra-2e19", "eventDate": "2026-11-27"}""");

        assertThat(prompts).hasSize(4);
        assertThat(draft).isEqualTo(new NoticeDraft(null, null, LocalDate.of(2026, 11, 27)));
    }

    @Test
    void aValueTheMessageDoesNotHaveIsDropped() {
        // qwen3:8b wrote AUR-2026-000123 for "a 2026-000123", with three wordings of the schema (lesson 06-08).
        NoticeDraft draft = extract(new Question("Minha apólice é a 2026-000123 e a placa é BRA2E19. Bati hoje."), """
                {"policyNumber": "AUR-2026-000123", "plate": "BRA2E19", "eventDate": "2026-11-28"}""");

        assertThat(draft).isEqualTo(new NoticeDraft(null, "BRA2E19", LocalDate.of(2026, 11, 28)));
    }
}
