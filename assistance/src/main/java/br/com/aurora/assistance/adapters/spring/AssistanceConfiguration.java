package br.com.aurora.assistance.adapters.spring;

import br.com.aurora.assistance.adapters.springai.ChatClientAssistantModel;
import br.com.aurora.assistance.adapters.springai.ChatClientNoticeExtractor;
import br.com.aurora.assistance.adapters.springai.MaskingAdvisor;
import br.com.aurora.assistance.adapters.springai.MaskingChatModel;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.DraftNotice;
import br.com.aurora.assistance.application.NoticeExtractor;
import java.time.Clock;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientBuilderCustomizer;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.compaction.ChatModelSummarizer;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.CompactionTrigger;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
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

    // Where the conversations are kept. Spring AI builds the SessionService on it. In memory, a restart loses every
    // conversation: lesson 07-04 keeps them in Postgres.
    @Bean
    SessionRepository sessionRepository() {
        return InMemorySessionRepository.builder().build();
    }

    // When the active view of a conversation is cut: past max-turns turns (lesson 07-03).
    @Bean
    CompactionTrigger compactionTrigger(@Value("${aurora.assistance.conversation.max-turns}") int maxTurns) {
        return new TurnCountTrigger(maxTurns);
    }

    // What stays in the view: the last keep-turns turns, whole. The cut turns stay in the log. With summarize, the
    // model writes a summary of them, and the summary stands in for them in the view.
    @Bean
    CompactionStrategy compactionStrategy(
            @Value("${aurora.assistance.conversation.keep-turns}") int keepTurns,
            @Value("${aurora.assistance.conversation.summarize}") boolean summarize,
            ChatModel chatModel) {
        var window = WindowCompactionStrategy.builder().lastTurns(keepTurns);
        if (summarize) {
            // The summarizer calls the model with no ChatClient, past the MaskingAdvisor: it sent BRA2E19 to the model.
            window.summarizer(
                    ChatModelSummarizer.builder(new MaskingChatModel(chatModel)).build());
        }
        return window.build();
    }

    // Only the assistant keeps sessions: the notice extraction reads one message, and a session advisor refuses a
    // call with no session id.
    @Bean
    AssistantModel assistantModel(
            ChatClient.Builder builder,
            SystemPrompt systemPrompt,
            SessionService sessions,
            CompactionTrigger trigger,
            CompactionStrategy strategy) {
        return new ChatClientAssistantModel(
                builder, systemPrompt, SessionAdvisors.builder(sessions).compaction(trigger, strategy));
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
