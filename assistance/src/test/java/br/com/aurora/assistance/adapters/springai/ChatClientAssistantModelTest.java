package br.com.aurora.assistance.adapters.springai;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.failure;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.aurora.assistance.application.AssistantModelUnavailable;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import com.openai.errors.OpenAIIoException;
import java.net.ConnectException;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Flux;

class ChatClientAssistantModelTest {

    private static final ConversationId CONVERSATION = new ConversationId("conversa-1");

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

    // A ChatModel that streams the answer in the given parts.
    private ChatModel streaming(String... parts) {
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                throw new UnsupportedOperationException("this model only streams");
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                prompts.add(prompt);
                return Flux.fromArray(parts)
                        .map(part -> new ChatResponse(List.of(new Generation(new AssistantMessage(part)))));
            }
        };
    }

    // The conversations of one test, in memory.
    private final SessionService sessions = DefaultSessionService.builder()
            .sessionRepository(InMemorySessionRepository.builder().build())
            .build();

    private ChatClientAssistantModel model(ChatModel chatModel) {
        return new ChatClientAssistantModel(ChatClient.builder(chatModel), SYSTEM, sessions);
    }

    @Test
    void sendsTheSystemPromptAndTheQuestion() {
        model(answering("Vou consultar a sua apólice.")).answer(CONVERSATION, QUESTION);

        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getSystemMessage().getText()).isEqualTo(SYSTEM.render());
        assertThat(prompt.getUserMessage().getText()).isEqualTo(QUESTION.text());
    }

    // INC-07: the second question goes to the model with the first one and its answer (lesson 07-02).
    @Test
    void answersWithWhatWasSaidBeforeInTheConversation() {
        var chatModel =
                ScriptedChatModel.of(text("Anotei. O guincho está a caminho."), text("Você informou a BRA2E19."));
        var model = model(chatModel);

        model.answer(CONVERSATION, new Question("A placa é BRA2E19 e preciso de guincho."));
        model.answer(CONVERSATION, new Question("Qual placa você anotou?"));

        assertThat(chatModel.prompts().getLast().getInstructions())
                .extracting(Message::getText)
                .containsExactly(
                        SYSTEM.render(),
                        "A placa é BRA2E19 e preciso de guincho.",
                        "Anotei. O guincho está a caminho.",
                        "Qual placa você anotou?");
    }

    @Test
    void anotherConversationStartsWithNothingSaid() {
        var chatModel = ScriptedChatModel.of(text("Anotei."), text("Qual placa?"));
        var model = model(chatModel);

        model.answer(CONVERSATION, new Question("A placa é BRA2E19."));
        model.answer(new ConversationId("conversa-2"), new Question("Qual placa você anotou?"));

        assertThat(chatModel.prompts().getLast().getInstructions())
                .extracting(Message::getText)
                .containsExactly(SYSTEM.render(), "Qual placa você anotou?");
    }

    @Test
    void aStreamedAnswerIsPartOfTheConversationToo() {
        var chatModel = ScriptedChatModel.of(text("Anotei ", "a placa."), text("A BRA2E19."));
        var model = model(chatModel);

        model.answer(CONVERSATION, new Question("A placa é BRA2E19."), part -> {});
        model.answer(CONVERSATION, new Question("Qual placa você anotou?"));

        assertThat(chatModel.prompts().getLast().getInstructions())
                .extracting(Message::getText)
                .contains("Anotei a placa.");
    }

    @Test
    void turnsTheTextIntoAnAnswer() {
        assertThat(model(answering("Vou consultar a sua apólice.")).answer(CONVERSATION, QUESTION))
                .contains(Answer.fromModel("Vou consultar a sua apólice."));
    }

    @Test
    void anAnswerWithNoTextIsEmpty() {
        assertThat(model(answering("  ")).answer(CONVERSATION, QUESTION)).isEmpty();
    }

    @Test
    void streamsTheAnswerInParts() {
        List<String> parts = new ArrayList<>();

        var answer =
                model(streaming("Vou ", "consultar ", "a sua apólice.")).answer(CONVERSATION, QUESTION, parts::add);

        assertThat(parts).containsExactly("Vou ", "consultar ", "a sua apólice.");
        assertThat(answer).contains(Answer.fromModel("Vou consultar a sua apólice."));
        assertThat(prompts.getFirst().getSystemMessage().getText()).isEqualTo(SYSTEM.render());
    }

    @Test
    void aModelOutOfReachIsUnavailableWhenStreamingToo() {
        ChatModel outOfReach = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                throw new UnsupportedOperationException("this model only streams");
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                return Flux.error(new WebClientRequestException(
                        new ConnectException("Connection refused"),
                        HttpMethod.POST,
                        URI.create("http://ollama:1/api/chat"),
                        HttpHeaders.EMPTY));
            }
        };

        assertThatThrownBy(() -> model(outOfReach).answer(CONVERSATION, QUESTION, part -> {}))
                .isInstanceOf(AssistantModelUnavailable.class)
                .hasCauseInstanceOf(WebClientRequestException.class);
    }

    // The OpenAI API out of reach, as ProviderContractCheck found it (lesson 06-12). In a stream, the SDK wraps the
    // failure in a CompletionException.
    @Test
    void theOpenAiApiOutOfReachIsUnavailable() {
        var outOfReach = ScriptedChatModel.of(
                failure(new OpenAIIoException("Request failed", new ConnectException("Connection refused"))),
                failure(new CompletionException(
                        new OpenAIIoException("Request failed", new ConnectException("Connection refused")))));

        assertThatThrownBy(() -> model(outOfReach).answer(CONVERSATION, QUESTION))
                .isInstanceOf(AssistantModelUnavailable.class)
                .hasCauseInstanceOf(OpenAIIoException.class);
        assertThatThrownBy(() -> model(outOfReach).answer(CONVERSATION, QUESTION, part -> {}))
                .isInstanceOf(AssistantModelUnavailable.class)
                .hasCauseInstanceOf(OpenAIIoException.class);
    }

    @Test
    void aModelOutOfReachIsUnavailable() {
        ChatModel outOfReach = prompt -> {
            throw new ResourceAccessException("I/O error on POST request for \"http://ollama:1/api/chat\"");
        };

        assertThatThrownBy(() -> model(outOfReach).answer(CONVERSATION, QUESTION))
                .isInstanceOf(AssistantModelUnavailable.class)
                .hasCauseInstanceOf(ResourceAccessException.class);
    }
}
