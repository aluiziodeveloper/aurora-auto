package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;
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
            new Question("Ontem um caminhão bateu na traseira do meu carro, placa BRA2E19.");

    private final List<Prompt> prompts = new ArrayList<>();

    private NoticeDraft extract(String json) {
        ChatModel model = prompt -> {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
        };
        return new ChatClientNoticeExtractor(ChatClient.builder(model), PROMPT).extract(MESSAGE);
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
}
