package br.com.aurora.assistance.adapters.springai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.assistance.application.AssistantModelUnavailable;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.Question;
import java.time.Clock;
import java.time.Instant;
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
import org.springframework.web.client.ResourceAccessException;

class ChatClientAssistantModelTest {

    private static final Question QUESTION = new Question("A minha apólice cobre a troca de vidros?");

    private static final SystemPrompt SYSTEM = new SystemPrompt(
            new ClassPathResource("prompts/assistant-system-v2.st"),
            Clock.fixed(Instant.parse("2026-11-28T15:00:00Z"), ZoneOffset.UTC));

    private final List<Prompt> prompts = new ArrayList<>();

    // A ChatModel that answers with a fixed text and keeps the prompts it got. No Ollama.
    private ChatModel answering(String text) {
        return prompt -> {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
        };
    }

    private static ChatClientAssistantModel model(ChatModel chatModel) {
        return new ChatClientAssistantModel(ChatClient.builder(chatModel), SYSTEM);
    }

    @Test
    void sendsTheSystemPromptAndTheQuestion() {
        model(answering("Vou consultar a sua apólice.")).answer(QUESTION);

        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getSystemMessage().getText()).isEqualTo(SYSTEM.render());
        assertThat(prompt.getUserMessage().getText()).isEqualTo(QUESTION.text());
    }

    @Test
    void turnsTheTextIntoAnAnswer() {
        assertThat(model(answering("Vou consultar a sua apólice.")).answer(QUESTION))
                .contains(Answer.fromModel("Vou consultar a sua apólice."));
    }

    @Test
    void anAnswerWithNoTextIsEmpty() {
        assertThat(model(answering("  ")).answer(QUESTION)).isEmpty();
    }

    @Test
    void aModelOutOfReachIsUnavailable() {
        ChatModel outOfReach = prompt -> {
            throw new ResourceAccessException("I/O error on POST request for \"http://ollama:1/api/chat\"");
        };

        assertThatThrownBy(() -> model(outOfReach).answer(QUESTION))
                .isInstanceOf(AssistantModelUnavailable.class)
                .hasCauseInstanceOf(ResourceAccessException.class);
    }
}
