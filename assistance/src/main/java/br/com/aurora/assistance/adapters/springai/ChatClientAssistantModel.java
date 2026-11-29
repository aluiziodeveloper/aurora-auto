package br.com.aurora.assistance.adapters.springai;

import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.AssistantModelUnavailable;
import br.com.aurora.assistance.domain.Answer;
import br.com.aurora.assistance.domain.Question;
import java.util.Optional;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.web.client.RestClientException;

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
        try {
            text = chatClient
                    .prompt()
                    .system(systemPrompt.render())
                    .user(question.text())
                    .call()
                    .content();
        } catch (RestClientException | TransientAiException | NonTransientAiException failure) {
            throw new AssistantModelUnavailable(failure);
        }
        return text == null || text.isBlank() ? Optional.empty() : Optional.of(Answer.fromModel(text));
    }
}
