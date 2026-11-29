package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.AssistantModelUnavailable;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.Question;
import com.openai.errors.OpenAIException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.reactive.function.client.WebClientException;

/** Adapter: the assistant model through the Spring AI ChatClient. */
public final class ChatClientAssistantModel implements AssistantModel {

    private final ChatClient chatClient;
    private final SystemPrompt systemPrompt;

    public ChatClientAssistantModel(ChatClient.Builder builder, SystemPrompt systemPrompt) {
        this.chatClient = builder.build();
        this.systemPrompt = systemPrompt;
    }

    @Override
    public Optional<Answer> answer(Question question) {
        String text;
        // OpenAIException: the OpenAI API out of reach or refusing; ProviderContractCheck found it (lesson 06-12).
        try {
            text = chatClient
                    .prompt()
                    .system(systemPrompt.render())
                    .user(question.text())
                    .call()
                    .content();
        } catch (OpenAIException | RestClientException | TransientAiException | NonTransientAiException failure) {
            throw new AssistantModelUnavailable(failure);
        }
        return text == null || text.isBlank() ? Optional.empty() : Optional.of(Answer.fromModel(text));
    }

    @Override
    public Optional<Answer> answer(Question question, Consumer<String> parts) {
        List<String> text;
        try {
            text = chatClient.prompt().system(systemPrompt.render()).user(question.text()).stream()
                    .content()
                    .doOnNext(parts)
                    .collectList()
                    .block();
        } catch (OpenAIException
                | RestClientException
                | WebClientException
                | TransientAiException
                | NonTransientAiException failure) {
            throw new AssistantModelUnavailable(failure);
        } catch (CompletionException wrapped) {
            // The OpenAI SDK streams through a CompletableFuture, and its failure comes wrapped (lesson 06-12).
            if (wrapped.getCause() instanceof OpenAIException failure) {
                throw new AssistantModelUnavailable(failure);
            }
            throw wrapped;
        }
        String whole = text == null ? "" : String.join("", text);
        return whole.isBlank() ? Optional.empty() : Optional.of(Answer.fromModel(whole));
    }
}
