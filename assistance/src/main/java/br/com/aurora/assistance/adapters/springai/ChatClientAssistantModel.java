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

    // Still the prompt of INC-06 (lesson 06-01). Lesson 06-06 moves it to a versioned template.
    static final String SYSTEM = """
            Você é o assistente virtual da Aurora Auto Seguros. Atenda os segurados com simpatia \
            e responda de forma direta e objetiva, em no máximo três frases.""";

    private final ChatClient chatClient;

    public ChatClientAssistantModel(ChatClient.Builder builder) {
        this.chatClient = builder.defaultSystem(SYSTEM).build();
    }

    @Override
    public Optional<Answer> answer(Question question) {
        String text;
        try {
            text = chatClient.prompt().user(question.text()).call().content();
        } catch (RestClientException | TransientAiException | NonTransientAiException failure) {
            throw new AssistantModelUnavailable(failure);
        }
        return text == null || text.isBlank() ? Optional.empty() : Optional.of(Answer.fromModel(text));
    }
}
