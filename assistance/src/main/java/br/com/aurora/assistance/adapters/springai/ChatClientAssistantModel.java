package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.AssistantModelUnavailable;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.Question;
import br.com.aurora.shared.domain.PersonalDataMask;
import com.openai.errors.OpenAIException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.ai.session.MessageFilter;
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

    // A consultation does not keep the question again: the turn of the other agent kept it (lesson 15-05).
    private static final MessageFilter NOT_THE_QUESTION_AGAIN = MessageFilter.byMessageType(MessageType.ASSISTANT);

    private final ChatClient chatClient;
    private final ChatClient consultation;
    private final SystemPrompt systemPrompt;
    private final PausedCalls pausedCalls;

    public ChatClientAssistantModel(ChatClient.Builder builder, SystemPrompt systemPrompt, SessionService sessions) {
        this(builder, systemPrompt, SessionAdvisors.builder(sessions));
    }

    /** With the session advisors already set up, with the compaction of the configuration (lesson 07-03). */
    public ChatClientAssistantModel(
            ChatClient.Builder builder, SystemPrompt systemPrompt, SessionAdvisors.Builder sessions) {
        this(builder, systemPrompt, sessions, PausedCalls.NONE);
    }

    /** With where the calls that wait for an adjuster are answered (lesson 08-10). */
    public ChatClientAssistantModel(
            ChatClient.Builder builder,
            SystemPrompt systemPrompt,
            SessionAdvisors.Builder sessions,
            PausedCalls pausedCalls) {
        ChatClient.Builder consulting = builder.clone();
        this.chatClient = builder.defaultAdvisors(sessions.build()).build();
        this.consultation = consulting
                .defaultAdvisors(sessions.memory(memory -> memory.messageFilter(NOT_THE_QUESTION_AGAIN))
                        .build())
                .build();
        this.systemPrompt = systemPrompt;
        this.pausedCalls = pausedCalls;
    }

    private ChatClientAssistantModel(ChatClient consultation, SystemPrompt systemPrompt, PausedCalls pausedCalls) {
        this.chatClient = consultation;
        this.consultation = consultation;
        this.systemPrompt = systemPrompt;
        this.pausedCalls = pausedCalls;
    }

    /**
     * The same assistant, answering a question another agent handed it for one turn (lesson 15-05; D113). It reads the
     * whole conversation, and does not keep the question again: the turn of the other agent kept it, and the question
     * twice in the session made the notice agent ask again for the policy. Its tools and its answer stay in the session,
     * and the tokens and the audit stay the conversation's.
     */
    public AssistantModel consultation() {
        return new ChatClientAssistantModel(consultation, systemPrompt, pausedCalls);
    }

    @Override
    public Optional<Answer> answer(ConversationId conversation, Question question) {
        String text;
        // RN02: what an adjuster decided since the last turn goes in first, as data (lesson 15-09).
        pausedCalls.beforeTurn(conversation);
        // OpenAIException: the OpenAI API out of reach or refusing; ProviderContractCheck found it (lesson 06-12).
        try {
            ChatResponse response = chatClient
                    .prompt()
                    .system(systemPrompt.render())
                    .user(question.text())
                    .advisors(SessionAdvisors.session(conversation.value()))
                    // RN04: one mask for the whole question, every round of the tool loop (12-03).
                    .toolContext(Map.of(MaskingAdvisor.MASK, new PersonalDataMask()))
                    .call()
                    .chatResponse();
            if (response == null || response.getResult() == null || pastTheBudgetOfToolCalls(response)) {
                return Optional.empty();
            }
            if (waitsForAnAdjuster(conversation, response)) {
                return Optional.of(Answer.WITH_ADJUSTER);
            }
            text = response.getResult().getOutput().getText();
        } catch (OpenAIException | RestClientException | TransientAiException | NonTransientAiException failure) {
            throw unavailable(failure);
        }
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        // T17: the output guardrail put the answer of the Aurora in place of the answer of the model (14-11).
        return Optional.of(
                text.equals(Answer.HIDDEN_CONTEXT_HELD.text()) ? Answer.HIDDEN_CONTEXT_HELD : Answer.fromModel(text));
    }

    @Override
    public Optional<Answer> answer(ConversationId conversation, Question question, Consumer<String> parts) {
        List<String> text;
        AtomicBoolean pastTheBudget = new AtomicBoolean();
        AtomicBoolean waiting = new AtomicBoolean();
        pausedCalls.beforeTurn(conversation);
        try {
            text = chatClient
                    .prompt()
                    .system(systemPrompt.render())
                    .user(question.text())
                    .advisors(SessionAdvisors.session(conversation.value()))
                    // RN04: one mask for the whole question, every round of the tool loop (12-03).
                    .toolContext(Map.of(MaskingAdvisor.MASK, new PersonalDataMask()))
                    .stream()
                    .chatResponse()
                    // The message of the limit comes as the last part: it never reaches the policyholder.
                    .filter(response -> {
                        if (pastTheBudgetOfToolCalls(response)) {
                            pastTheBudget.set(true);
                        }
                        // The pause is the last part, with the tool calls and their keys (lesson 08-10).
                        if (waitsForAnAdjuster(conversation, response)) {
                            waiting.set(true);
                        }
                        return !pastTheBudget.get() && !waiting.get();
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
            throw unavailable(failure);
        } catch (CompletionException wrapped) {
            // The OpenAI SDK streams through a CompletableFuture, and its failure comes wrapped (lesson 06-12).
            if (wrapped.getCause() instanceof OpenAIException failure) {
                throw unavailable(failure);
            }
            throw wrapped;
        }
        if (pastTheBudget.get()) {
            return Optional.empty();
        }
        if (waiting.get()) {
            return Optional.of(Answer.WITH_ADJUSTER);
        }
        String whole = text == null ? "" : String.join("", text);
        if (whole.isBlank()) {
            return Optional.empty();
        }
        // T17: in a stream, the answer of the Aurora comes after the parts that went out before the copy (14-11).
        return Optional.of(
                whole.endsWith(Answer.HIDDEN_CONTEXT_HELD.text())
                        ? Answer.HIDDEN_CONTEXT_HELD
                        : Answer.fromModel(whole));
    }

    // In INC-18 the turns went to a person with no line in the log about the model (lesson 18-01).
    private static AssistantModelUnavailable unavailable(Exception failure) {
        LOG.log(
                System.Logger.Level.WARNING,
                "The model is unavailable, the turn goes to a person: " + failure.getMessage());
        return new AssistantModelUnavailable(failure);
    }

    // RN02: a tool call the confirmation policy stopped. No call of the turn ran, and the text of the reply is the
    // model's, often empty: only the response tells the pause apart. Keeping the call for the adjuster is the work of
    // module 15; the log keeps it until then, and the session answers it for the next turn (lesson 08-10).
    private boolean waitsForAnAdjuster(ConversationId conversation, ChatResponse response) {
        if (!ToolCallDecisions.isAwaitingDecision(response)) {
            return false;
        }
        Generation result = response.getResult();
        List<AssistantMessage.ToolCall> calls =
                result == null ? List.of() : result.getOutput().getToolCalls();
        LOG.log(
                System.Logger.Level.WARNING,
                "Turn waits for an adjuster: "
                        + calls.stream()
                                .map(call -> call.name() + " " + call.arguments())
                                .toList());
        pausedCalls.waiting(conversation, calls);
        return true;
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
