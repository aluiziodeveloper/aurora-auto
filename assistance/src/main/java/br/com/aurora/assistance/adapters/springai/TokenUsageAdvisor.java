package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.ConversationTokens;
import br.com.aurora.assistance.domain.ConversationId;
import br.com.aurora.assistance.domain.TokenBudget;
import br.com.aurora.assistance.domain.TokenUsage;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.ai.chat.client.ChatClientMessageAggregator;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;

/**
 * RN14: adds what each turn spent to its conversation. It sits outside the ToolCallingAdvisor (HIGHEST_PRECEDENCE +
 * 300), which adds up the usage of every round of the tool loop into the response of the turn (lesson 08-07). The
 * summary of a compaction calls the model outside the ChatClient, and is not counted.
 *
 * <p>Lesson 16-08: the turn keeps what went in and what came out, apart, and is measured in aurora.turn.tokens, with no
 * conversation in the metric, as a metric with a tag for each conversation would grow without end. The turn that spends
 * the budget is counted in aurora.token.budget.spent and leaves a line in the log with its conversation: the metric
 * says how many conversations ran out, the log says which, and the session says how much each one spent.
 */
public final class TokenUsageAdvisor implements CallAdvisor, StreamAdvisor {

    private static final ChatClientMessageAggregator AGGREGATOR = new ChatClientMessageAggregator();

    private static final Logger LOG = LoggerFactory.getLogger(TokenUsageAdvisor.class);

    private final ConversationTokens tokens;
    private final TokenBudget budget;
    private final MeterRegistry registry;

    public TokenUsageAdvisor(ConversationTokens tokens, TokenBudget budget, MeterRegistry registry) {
        this.tokens = tokens;
        this.budget = budget;
        this.registry = registry;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        ChatClientResponse response = chain.nextCall(request);
        spend(request, response.chatResponse());
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        return AGGREGATOR.aggregateChatClientResponse(
                chain.nextStream(request), whole -> spend(request, whole.chatResponse()));
    }

    private void spend(ChatClientRequest request, @Nullable ChatResponse response) {
        Object conversation = request.context().get(SessionMemoryAdvisor.SESSION_ID_CONTEXT_KEY);
        if (response == null || !(conversation instanceof String id)) {
            return;
        }
        Usage usage = response.getMetadata().getUsage();
        TokenUsage turn = new TokenUsage(tokensOf(usage.getPromptTokens()), tokensOf(usage.getCompletionTokens()));
        if (turn.total() == 0) {
            return;
        }
        ConversationId spender = new ConversationId(id);
        int before = tokens.spent(spender);
        tokens.spend(spender, turn);
        measure(turn);
        if (budget.allows(before) && !budget.allows(before + turn.total())) {
            Counter.builder("aurora.token.budget.spent")
                    .description("Conversations whose last turn spent the token budget (RN14)")
                    .register(registry)
                    .increment();
            try (MDC.MDCCloseable inTheLog = MDC.putCloseable(AuditedToolCalls.CONVERSATION, id)) {
                LOG.warn(
                        "Token budget spent: {} of {} tokens; the next turn goes to a person",
                        before + turn.total(),
                        budget.tokens());
            }
        }
    }

    private void measure(TokenUsage turn) {
        summary("input").record(turn.input());
        summary("output").record(turn.output());
    }

    private DistributionSummary summary(String type) {
        return DistributionSummary.builder("aurora.turn.tokens")
                .description("The tokens of a turn of the assistant, every round of the tool loop added up (RN14)")
                .baseUnit("tokens")
                .tag("type", type)
                .register(registry);
    }

    private static int tokensOf(@Nullable Integer tokens) {
        return tokens == null ? 0 : tokens;
    }

    @Override
    public String getName() {
        return "TokenUsageAdvisor";
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}
