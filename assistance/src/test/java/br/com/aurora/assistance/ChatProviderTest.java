package br.com.aurora.assistance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** The provider is configuration: spring.ai.model.chat picks the ChatModel, and nothing else changes (lesson 06-11). */
class ChatProviderTest {

    @Nested
    @SpringBootTest
    class ByDefault {

        @Autowired
        ChatModel chatModel;

        @Test
        void theAssistantTalksToTheOllama() {
            assertThat(chatModel).isInstanceOf(OllamaChatModel.class);
        }
    }

    @Nested
    @SpringBootTest(properties = "spring.ai.model.chat=openai")
    class WithTheOpenAiProvider {

        @Autowired
        ChatModel chatModel;

        @Test
        void theAssistantTalksToTheOpenAiApi() {
            assertThat(chatModel).isInstanceOf(OpenAiChatModel.class);
        }
    }
}
