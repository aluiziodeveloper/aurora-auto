package br.com.aurora.assistance.adapters.spring;

import br.com.aurora.assistance.adapters.springai.ChatClientAssistantModel;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.AssistantModel;
import java.time.Clock;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration(proxyBeanMethods = false)
class AssistanceConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    // Which version of the prompt the assistant uses: aurora.assistance.system-prompt in application.yaml.
    @Bean
    SystemPrompt systemPrompt(@Value("${aurora.assistance.system-prompt}") Resource resource, Clock clock) {
        return new SystemPrompt(resource, clock);
    }

    @Bean
    AssistantModel assistantModel(ChatClient.Builder builder, SystemPrompt systemPrompt) {
        return new ChatClientAssistantModel(builder, systemPrompt);
    }

    @Bean
    AnswerQuestion answerQuestion(AssistantModel model) {
        return new AnswerQuestion(model);
    }
}
