package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AssistantModelUnavailable;
import br.com.aurora.assistance.application.NoticeExtractor;
import br.com.aurora.assistance.domain.NoticeDraft;
import br.com.aurora.assistance.domain.Question;
import com.openai.errors.OpenAIException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.web.client.RestClientException;

/** Adapter: the claim notice fields through the ChatClient's structured output. */
public final class ChatClientNoticeExtractor implements NoticeExtractor {

    private final ChatClient chatClient;
    private final SystemPrompt systemPrompt;

    public ChatClientNoticeExtractor(ChatClient.Builder builder, SystemPrompt systemPrompt) {
        this.chatClient = builder.build();
        this.systemPrompt = systemPrompt;
    }

    @Override
    public NoticeDraft extract(Question message) {
        ExtractedNotice extracted;
        // OpenAIException: the OpenAI API out of reach or refusing; ProviderContractCheck found it (lesson 06-12).
        try {
            extracted = chatClient
                    .prompt()
                    .system(systemPrompt.render())
                    .user(message.text())
                    .call()
                    // Checks the answer against the schema; on a mismatch, asks again with the error, up to 3 more
                    // times.
                    .entity(ExtractedNotice.class, spec -> spec.validateSchema());
        } catch (OpenAIException | RestClientException | TransientAiException | NonTransientAiException failure) {
            throw new AssistantModelUnavailable(failure);
        }
        return extracted == null ? NoticeDraft.EMPTY : extracted.toDraft(message);
    }
}
