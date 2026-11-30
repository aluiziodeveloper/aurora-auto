package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.AssistantModelUnavailable;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import com.openai.errors.OpenAIException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.web.client.RestClientException;
import org.springframework.web.reactive.function.client.WebClientException;

/**
 * Adapter: the assistant model through the Spring AI ChatClient. Each conversation is a session: the session advisors
 * put what was said before in the prompt, and keep the question and the answer.
 */
public final class ChatClientAssistantModel implements AssistantModel {

    private static final System.Logger LOG = System.getLogger(ChatClientAssistantModel.class.getName());

    private final ChatClient chatClient;
    private final SystemPrompt systemPrompt;

    public ChatClientAssistantModel(ChatClient.Builder builder, SystemPrompt systemPrompt, SessionService sessions) {
        this(builder, systemPrompt, SessionAdvisors.builder(sessions));
    }

    /** With the session advisors already set up, with the compaction of the configuration (lesson 07-03). */
    public ChatClientAssistantModel(
            ChatClient.Builder builder, SystemPrompt systemPrompt, SessionAdvisors.Builder sessions) {
        this.chatClient = builder.defaultAdvisors(sessions.build()).build();
        this.systemPrompt = systemPrompt;
    }

    @Override
    public Optional<Answer> answer(ConversationId conversation, Question question) {
        String text;
        // OpenAIException: the OpenAI API out of reach or refusing; ProviderContractCheck found it (lesson 06-12).
        try {
            ChatResponse response = chatClient
                    .prompt()
                    .system(systemPrompt.render())
                    .user(question.text())
                    .advisors(SessionAdvisors.session(conversation.value()))
                    .call()
                    .chatResponse();
            if (response == null || response.getResult() == null || pastTheBudgetOfToolCalls(response)) {
                return Optional.empty();
            }
            text = response.getResult().getOutput().getText();
        } catch (OpenAIException | RestClientException | TransientAiException | NonTransientAiException failure) {
            throw new AssistantModelUnavailable(failure);
        }
        return text == null || text.isBlank() ? Optional.empty() : Optional.of(Answer.fromModel(text));
    }

    @Override
    public Optional<Answer> answer(ConversationId conversation, Question question, Consumer<String> parts) {
        List<String> text;
        AtomicBoolean pastTheBudget = new AtomicBoolean();
        try {
            text = chatClient
                    .prompt()
                    .system(systemPrompt.render())
                    .user(question.text())
                    .advisors(SessionAdvisors.session(conversation.value()))
                    .stream()
                    .chatResponse()
                    // The message of the limit comes as the last part: it never reaches the policyholder.
                    .filter(response -> {
                        if (pastTheBudgetOfToolCalls(response)) {
                            pastTheBudget.set(true);
                        }
                        return !pastTheBudget.get();
                    })
                    .mapNotNull(response -> response.getResult() == null
                            ? null
                            : response.getResult().getOutput().getText())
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
        if (pastTheBudget.get()) {
            return Optional.empty();
        }
        String whole = text == null ? "" : String.join("", text);
        return whole.isBlank() ? Optional.empty() : Optional.of(Answer.fromModel(whole));
    }

    // RN14: past the limits of spring.ai.tools.limits, the ToolCallingAdvisor ends the turn with the message of the
    // limit
    // as the answer. The policyholder gets the hand-off instead, and the log keeps the reason (lesson 08-07).
    private static boolean pastTheBudgetOfToolCalls(ChatResponse response) {
        Generation result = response.getResult();
        if (result == null
                || !ToolCallLimitExceededException.FINISH_REASON.equals(
                        result.getMetadata().getFinishReason())) {
            return false;
        }
        LOG.log(
                System.Logger.Level.WARNING,
                "Turn past the budget of tool calls: " + result.getOutput().getText());
        return true;
    }
}
