package br.com.aurora.assistance.adapters.springai;

import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.failure;
import static br.com.aurora.assistance.adapters.springai.ScriptedChatModel.text;

import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.AssistantModelContract;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.client.ResourceAccessException;

/** The contract of the port with the scripted model: in the build, in milliseconds. */
class ScriptedAssistantModelTest extends AssistantModelContract {

    private static final SystemPrompt SYSTEM = new SystemPrompt(
            new ClassPathResource("prompts/assistant-system-v2.st"),
            Clock.fixed(Instant.parse("2026-11-28T15:00:00Z"), ZoneOffset.UTC));

    private static AssistantModel over(ChatModel chatModel) {
        return new ChatClientAssistantModel(
                ChatClient.builder(chatModel).defaultAdvisors(new MaskingAdvisor()),
                SYSTEM,
                DefaultSessionService.builder()
                        .sessionRepository(InMemorySessionRepository.builder().build())
                        .build());
    }

    @Override
    protected AssistantModel model() {
        return over(ScriptedChatModel.of(text("Vou ", "consultar ", "a sua apólice.")));
    }

    // What the Ollama API throws with the model out of reach (lesson 06-04).
    @Override
    protected AssistantModel unreachable() {
        return over(ScriptedChatModel.of(
                failure(new ResourceAccessException("I/O error on POST request for \"http://ollama:1/api/chat\""))));
    }

    @Override
    protected Duration patience() {
        return Duration.ofSeconds(1);
    }
}
