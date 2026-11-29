package br.com.aurora.assistance.adapters.spring;

import br.com.aurora.assistance.adapters.springai.ChatClientAssistantModel;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.AssistantModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class AssistanceConfiguration {

    @Bean
    AssistantModel assistantModel(ChatClient.Builder builder) {
        return new ChatClientAssistantModel(builder);
    }

    @Bean
    AnswerQuestion answerQuestion(AssistantModel model) {
        return new AnswerQuestion(model);
    }
}
