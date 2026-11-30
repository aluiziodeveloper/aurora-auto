package br.com.aurora.assistance.adapters.spring;

import br.com.aurora.assistance.adapters.policy.PolicyContextCoverages;
import br.com.aurora.assistance.adapters.springai.ChatClientAssistantModel;
import br.com.aurora.assistance.adapters.springai.ChatClientNoticeExtractor;
import br.com.aurora.assistance.adapters.springai.CoverageTools;
import br.com.aurora.assistance.adapters.springai.MaskingAdvisor;
import br.com.aurora.assistance.adapters.springai.MaskingChatModel;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.adapters.springai.ToolProblems;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.application.DraftNotice;
import br.com.aurora.assistance.application.ListCoverages;
import br.com.aurora.assistance.application.NoticeExtractor;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.adapters.memory.InMemoryVehicleValueTable;
import br.com.aurora.policy.application.PolicyQueries;
import java.time.Clock;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientBuilderCustomizer;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.compaction.ChatModelSummarizer;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.CompactionTrigger;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.ai.session.tool.SessionRecallTools;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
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
            CompactionStrategy strategy,
            CheckCoverage checkCoverage,
            ListCoverages listCoverages) {
        // conversation_search: the model searches the whole log, also what the compaction took out of the view. The
        // session advisors put the id of the conversation in the tool context, where the tool looks for it.
        // checkCoverage and listCoverages: the model asks the policy, through a use case per question (08-03, 08-05).
        builder.defaultTools(
                SessionRecallTools.builder(sessions).build(), new CoverageTools(checkCoverage, listCoverages));
        return new ChatClientAssistantModel(
                builder,
                systemPrompt,
                SessionAdvisors.builder(sessions).compaction(trigger, strategy).sessionIdInToolContext(true));
    }

    // Until the MCP client of module 12, the assistant asks the policy context in the same process (D49). The policies
    // stay in memory, as in the backoffice, until the policy context gets a database.
    @Bean
    InMemoryPolicyRepository policyRepository() {
        return new InMemoryPolicyRepository();
    }

    @Bean
    PolicyContextCoverages policyCoverages(InMemoryPolicyRepository policies) {
        return new PolicyContextCoverages(new PolicyQueries(policies, new InMemoryVehicleValueTable()));
    }

    @Bean
    CheckCoverage checkCoverage(PolicyContextCoverages policies, Clock clock) {
        return new CheckCoverage(policies, clock);
    }

    @Bean
    ListCoverages listCoverages(PolicyContextCoverages policies, Clock clock) {
        return new ListCoverages(policies, clock);
    }

    // What the model reads when a tool fails outside its use case: a problem with what to do, never the message of the
    // exception (lesson 08-06). The ToolCallingManager of Spring AI takes this bean in place of its default processor.
    @Bean
    ToolExecutionExceptionProcessor toolProblems() {
        return new ToolProblems();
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
