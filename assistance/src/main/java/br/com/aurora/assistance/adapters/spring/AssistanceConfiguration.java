package br.com.aurora.assistance.adapters.spring;

import br.com.aurora.assistance.adapters.springai.ChatClientAssistantModel;
import br.com.aurora.assistance.adapters.springai.ChatClientNoticeExtractor;
import br.com.aurora.assistance.adapters.springai.MaskingAdvisor;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.DraftNotice;
import br.com.aurora.assistance.application.NoticeExtractor;
import java.time.Clock;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientBuilderCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration(proxyBeanMethods = false)
class AssistanceConfiguration {

    // RN04: every ChatClient the assistant builds masks the personal data before the model (lesson 06-10).
    @Bean
    ChatClientBuilderCustomizer masking() {
        return builder -> builder.defaultAdvisors(new MaskingAdvisor());
    }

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

    @Bean
    NoticeExtractor noticeExtractor(
            ChatClient.Builder builder,
            @Value("${aurora.assistance.notice-extraction-prompt}") Resource resource,
            Clock clock) {
        return new ChatClientNoticeExtractor(builder, new SystemPrompt(resource, clock));
    }

    @Bean
    DraftNotice draftNotice(NoticeExtractor extractor, Clock clock) {
        return new DraftNotice(extractor, clock);
    }
}
