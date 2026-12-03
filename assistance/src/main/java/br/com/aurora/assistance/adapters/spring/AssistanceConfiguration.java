package br.com.aurora.assistance.adapters.spring;

import br.com.aurora.assistance.adapters.claims.HttpRepairEstimates;
import br.com.aurora.assistance.adapters.knowledge.KnowledgeContextAnswers;
import br.com.aurora.assistance.adapters.policy.PolicyContextCoverages;
import br.com.aurora.assistance.adapters.springai.ApprovalLimitConfirmation;
import br.com.aurora.assistance.adapters.springai.AuditedToolCalls;
import br.com.aurora.assistance.adapters.springai.ChatClientAssistantModel;
import br.com.aurora.assistance.adapters.springai.ChatClientNoticeExtractor;
import br.com.aurora.assistance.adapters.springai.CoverageTools;
import br.com.aurora.assistance.adapters.springai.DocumentTools;
import br.com.aurora.assistance.adapters.springai.MaskingAdvisor;
import br.com.aurora.assistance.adapters.springai.MaskingChatModel;
import br.com.aurora.assistance.adapters.springai.RepairTools;
import br.com.aurora.assistance.adapters.springai.SessionConversationTokens;
import br.com.aurora.assistance.adapters.springai.SessionPausedCalls;
import br.com.aurora.assistance.adapters.springai.SessionToolAudit;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.adapters.springai.TokenUsageAdvisor;
import br.com.aurora.assistance.adapters.springai.ToolCallLimitProblems;
import br.com.aurora.assistance.adapters.springai.ToolProblems;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.AuroraDocuments;
import br.com.aurora.assistance.application.AuthorizeRepair;
import br.com.aurora.assistance.application.CheckCoverage;
import br.com.aurora.assistance.application.ConversationTokens;
import br.com.aurora.assistance.application.DraftNotice;
import br.com.aurora.assistance.application.ListCoverages;
import br.com.aurora.assistance.application.NoticeExtractor;
import br.com.aurora.assistance.application.RepairEstimates;
import br.com.aurora.assistance.application.ToolInvocations;
import br.com.aurora.assistance.domain.TokenBudget;
import br.com.aurora.knowledge.adapters.springai.CitedAnswers;
import br.com.aurora.knowledge.adapters.springai.CorpusIndex;
import br.com.aurora.knowledge.adapters.springai.CorpusSearch;
import br.com.aurora.policy.adapters.memory.InMemoryPolicyRepository;
import br.com.aurora.policy.adapters.memory.InMemoryVehicleValueTable;
import br.com.aurora.policy.application.PolicyQueries;
import java.time.Clock;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientBuilderCustomizer;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.compaction.ChatModelSummarizer;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.CompactionTrigger;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.ai.session.tool.SessionRecallTools;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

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
            ListCoverages listCoverages,
            AuthorizeRepair authorizeRepair,
            AuroraDocuments documents,
            ConversationTokens tokens) {
        // conversation_search: the model searches the whole log, also what the compaction took out of the view. The
        // session advisors put the id of the conversation in the tool context, where the tool looks for it.
        // checkCoverage and listCoverages: the model asks the policy, through a use case per question (08-03, 08-05).
        // authorizeRepair: the model asks for the authorization of a repair; RN02 says who answers (08-10).
        // consultDocuments: the model asks the documents of the Aurora when a question needs them (09-11).
        builder.defaultTools(
                SessionRecallTools.builder(sessions).build(),
                new CoverageTools(checkCoverage, listCoverages),
                new RepairTools(authorizeRepair),
                new DocumentTools(documents));
        // RN14: each turn adds what it spent to its conversation, every round of the tool loop counted (08-07).
        builder.defaultAdvisors(new TokenUsageAdvisor(tokens));
        return new ChatClientAssistantModel(
                builder,
                systemPrompt,
                SessionAdvisors.builder(sessions).compaction(trigger, strategy).sessionIdInToolContext(true),
                // RN02: a call that waits for an adjuster is answered in the session, for the next turn (08-10).
                new SessionPausedCalls(sessions));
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

    // The passages of the corpus, in the table knowledge.passage of the database of spring.datasource.url. The
    // assistant
    // only searches it: the table and its passages come from the index of the knowledge context (D60).
    @Bean
    VectorStore corpusPassages(JdbcTemplate jdbc, EmbeddingModel embeddingModel) {
        return CorpusIndex.searchOnly(jdbc, embeddingModel);
    }

    // The documents of the Aurora: the passages the insured may read (RN03), and the cited answer of lesson 09-08, with
    // a ChatClient of its own. The customizer of this class puts the MaskingAdvisor on it too (RN04).
    @Bean
    AuroraDocuments auroraDocuments(
            VectorStore passages,
            ChatClient.Builder builder,
            @Value("${aurora.assistance.cited-answer-prompt}") Resource citedAnswerPrompt) {
        return new KnowledgeContextAnswers(new CorpusSearch(passages), new CitedAnswers(builder, citedAnswerPrompt));
    }

    @Bean
    CheckCoverage checkCoverage(PolicyContextCoverages policies, Clock clock) {
        return new CheckCoverage(policies, clock);
    }

    @Bean
    ListCoverages listCoverages(PolicyContextCoverages policies, Clock clock) {
        return new ListCoverages(policies, clock);
    }

    // The repair estimates are in the claims API of the back office, asked over HTTP until the MCP client of module 12
    // (D55).
    @Bean
    RepairEstimates repairEstimates(
            RestClient.Builder builder, @Value("${aurora.assistance.claims-api-url}") String claimsApiUrl) {
        return new HttpRepairEstimates(builder.baseUrl(claimsApiUrl).build());
    }

    @Bean
    AuthorizeRepair authorizeRepair(RepairEstimates estimates) {
        return new AuthorizeRepair(estimates);
    }

    // RN02: above the approval limit, a call to authorizeRepair waits for an adjuster. The auto-configured
    // ToolCallingManager adds every ToolCallConfirmationPolicy bean to the ones of the annotation and the properties.
    @Bean
    ApprovalLimitConfirmation approvalLimitConfirmation(AuthorizeRepair authorizeRepair) {
        return new ApprovalLimitConfirmation(authorizeRepair);
    }

    // RN14: the ToolCallingManager the auto-configuration builds, with the limits of spring.ai.tools.limits, wrapped so
    // that the model reads a breached limit as a problem in Portuguese (lesson 08-07). A BeanPostProcessor keeps every
    // setting of the auto-configured manager; static, because it runs before the other beans of this class.
    // RN13: outside it, every call becomes a ToolInvoked, with the result the model read (lesson 08-11). The beans it
    // needs are looked up when the manager is created, and the port when a call ends.
    @Bean
    static BeanPostProcessor toolCallLimitProblems(
            ObjectProvider<ToolInvocations> invocations, ObjectProvider<Clock> clock) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                return bean instanceof ToolCallingManager manager
                                && !(bean instanceof ToolCallLimitProblems)
                                && !(bean instanceof AuditedToolCalls)
                        ? new AuditedToolCalls(
                                new ToolCallLimitProblems(manager),
                                event -> invocations.getObject().invoked(event),
                                clock.getObject())
                        : bean;
            }
        };
    }

    // RN13: the ToolInvoked events, published to Spring; the session of the conversation keeps them (lesson 08-11).
    @Bean
    ToolInvocations toolInvocations(ApplicationEventPublisher publisher) {
        return new SpringToolInvocations(publisher);
    }

    @Bean
    SessionToolAudit sessionToolAudit(SessionService sessions) {
        return new SessionToolAudit(sessions);
    }

    // What the model reads when a tool fails outside its use case: a problem with what to do, never the message of the
    // exception (lesson 08-06). The ToolCallingManager of Spring AI takes this bean in place of its default processor.
    @Bean
    ToolExecutionExceptionProcessor toolProblems() {
        return new ToolProblems();
    }

    // RN14: the tokens each conversation spent, as events of its session (lesson 08-07).
    @Bean
    ConversationTokens conversationTokens(SessionService sessions) {
        return new SessionConversationTokens(sessions);
    }

    @Bean
    AnswerQuestion answerQuestion(
            AssistantModel model,
            ConversationTokens tokens,
            @Value("${aurora.assistance.conversation.token-budget}") int tokenBudget) {
        return new AnswerQuestion(model, tokens, new TokenBudget(tokenBudget));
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
