package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.ConversationTokens;
import br.com.aurora.assistance.domain.ConversationId;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClientMessageAggregator;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;

/**
 * RN14: adds what each turn spent to its conversation. It sits outside the ToolCallingAdvisor (HIGHEST_PRECEDENCE +
 * 300), which adds up the usage of every round of the tool loop into the response of the turn (lesson 08-07). The
 * summary of a compaction calls the model outside the ChatClient, and is not counted.
 */
public final class TokenUsageAdvisor implements CallAdvisor, StreamAdvisor {

    private static final ChatClientMessageAggregator AGGREGATOR = new ChatClientMessageAggregator();

    private final ConversationTokens tokens;

    public TokenUsageAdvisor(ConversationTokens tokens) {
        this.tokens = tokens;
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
        int spent = response.getMetadata().getUsage().getTotalTokens();
        if (spent > 0) {
            tokens.spend(new ConversationId(id), spent);
        }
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
