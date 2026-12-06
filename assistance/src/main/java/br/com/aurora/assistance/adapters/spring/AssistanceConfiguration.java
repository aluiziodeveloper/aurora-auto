package br.com.aurora.assistance.adapters.spring;

import br.com.aurora.assistance.adapters.claims.HttpClaimCases;
import br.com.aurora.assistance.adapters.claims.HttpClaimInspections;
import br.com.aurora.assistance.adapters.claims.HttpClaimNotices;
import br.com.aurora.assistance.adapters.claims.HttpRepairEstimates;
import br.com.aurora.assistance.adapters.knowledge.KnowledgeContextAnswers;
import br.com.aurora.assistance.adapters.partners.A2aShopNegotiation;
import br.com.aurora.assistance.adapters.partners.McpRepairShop;
import br.com.aurora.assistance.adapters.partners.PartnerToolCatalog;
import br.com.aurora.assistance.adapters.springai.AdjusterRequests;
import br.com.aurora.assistance.adapters.springai.AgentTools;
import br.com.aurora.assistance.adapters.springai.ApprovalLimitConfirmation;
import br.com.aurora.assistance.adapters.springai.AuditedToolCalls;
import br.com.aurora.assistance.adapters.springai.ChatClientAssistantModel;
import br.com.aurora.assistance.adapters.springai.ChatClientNoticeExtractor;
import br.com.aurora.assistance.adapters.springai.ChatClientSpecialist;
import br.com.aurora.assistance.adapters.springai.DocumentTools;
import br.com.aurora.assistance.adapters.springai.HandoffTools;
import br.com.aurora.assistance.adapters.springai.InspectionTools;
import br.com.aurora.assistance.adapters.springai.MaskingAdvisor;
import br.com.aurora.assistance.adapters.springai.MaskingChatModel;
import br.com.aurora.assistance.adapters.springai.NoticeTools;
import br.com.aurora.assistance.adapters.springai.OutputGuardrailAdvisor;
import br.com.aurora.assistance.adapters.springai.RepairShopTools;
import br.com.aurora.assistance.adapters.springai.RepairTools;
import br.com.aurora.assistance.adapters.springai.SessionConversationAgents;
import br.com.aurora.assistance.adapters.springai.SessionConversationClaims;
import br.com.aurora.assistance.adapters.springai.SessionConversationTokens;
import br.com.aurora.assistance.adapters.springai.SessionPausedCalls;
import br.com.aurora.assistance.adapters.springai.SessionToolAudit;
import br.com.aurora.assistance.adapters.springai.SystemPrompt;
import br.com.aurora.assistance.adapters.springai.TokenUsageAdvisor;
import br.com.aurora.assistance.adapters.springai.ToolCallLimitProblems;
import br.com.aurora.assistance.adapters.springai.ToolProblems;
import br.com.aurora.assistance.adapters.springai.UnknownToolCalls;
import br.com.aurora.assistance.application.AgentName;
import br.com.aurora.assistance.application.AnalyzeClaim;
import br.com.aurora.assistance.application.AnswerQuestion;
import br.com.aurora.assistance.application.AssistantModel;
import br.com.aurora.assistance.application.AttendConversation;
import br.com.aurora.assistance.application.AuroraDocuments;
import br.com.aurora.assistance.application.AuthorizeRepair;
import br.com.aurora.assistance.application.ClaimCases;
import br.com.aurora.assistance.application.ClaimInspections;
import br.com.aurora.assistance.application.ClaimNotices;
import br.com.aurora.assistance.application.ConversationAgents;
import br.com.aurora.assistance.application.ConversationClaims;
import br.com.aurora.assistance.application.ConversationTokens;
import br.com.aurora.assistance.application.DraftNotice;
import br.com.aurora.assistance.application.Handoffs;
import br.com.aurora.assistance.application.NoticeExtractor;
import br.com.aurora.assistance.application.NoticeReceipts;
import br.com.aurora.assistance.application.RepairEstimates;
import br.com.aurora.assistance.application.RepairShop;
import br.com.aurora.assistance.application.ReportClaimByConversation;
import br.com.aurora.assistance.application.ReviewReasonsSpecialist;
import br.com.aurora.assistance.application.ShopEstimates;
import br.com.aurora.assistance.application.ToolInvocations;
import br.com.aurora.assistance.application.VehicleConditionSpecialist;
import br.com.aurora.assistance.domain.ClaimPart;
import br.com.aurora.assistance.domain.InputGuardrail;
import br.com.aurora.assistance.domain.OutputGuardrail;
import br.com.aurora.assistance.domain.TokenBudget;
import br.com.aurora.knowledge.adapters.springai.CitedAnswers;
import br.com.aurora.knowledge.adapters.springai.CorpusIndex;
import br.com.aurora.knowledge.adapters.springai.CorpusSearch;
import io.micrometer.core.instrument.MeterRegistry;
import io.modelcontextprotocol.modern.client.McpClient;
import io.modelcontextprotocol.modern.client.McpSyncClient;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientBuilderCustomizer;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.mcp.client.common.autoconfigure.properties.McpStreamableHttpClientProperties;
import org.springframework.ai.mcp.client.common.autoconfigure.properties.McpStreamableHttpClientProperties.ConnectionParameters;
import org.springframework.ai.mcp.customizer.McpClientCustomizer;
import org.springframework.ai.mcp.modern.client.McpModernToolFilter;
import org.springframework.ai.mcp.modern.client.SyncModernMcpConnection;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.compaction.ChatModelSummarizer;
import org.springframework.ai.session.compaction.CompactionStrategy;
import org.springframework.ai.session.compaction.CompactionTrigger;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.ai.session.compaction.WindowCompactionStrategy;
import org.springframework.ai.session.tool.SessionRecallTools;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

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
    ChatClientAssistantModel assistantModel(
            ChatClient.Builder builder,
            SystemPrompt systemPrompt,
            SessionService sessions,
            CompactionTrigger trigger,
            CompactionStrategy strategy,
            SyncMcpToolCallbackProvider serverTools,
            @Value("${aurora.assistance.agents.assistant.tools}") List<String> tools,
            @Value("${aurora.assistance.agents.assistant.required}") List<String> required,
            AuthorizeRepair authorizeRepair,
            AuroraDocuments documents,
            ShopEstimates shopEstimates,
            ConversationTokens tokens,
            @Value("${aurora.assistance.conversation.token-budget}") int tokenBudget,
            MeterRegistry registry,
            Handoffs handoffs) {
        // conversation_search: the model searches the whole log, also what the compaction took out of the view. The
        // session advisors put the id of the conversation in the tool context, where the tool looks for it.
        // authorizeRepair: the model asks for the authorization of a repair; RN02 says who answers (08-10).
        // consultDocuments: the model asks the documents of the Aurora when a question needs them (09-11).
        // requestShopEstimate: the estimate of the partner shop, in the words of the Aurora (12-03), revised by the
        // agent of the shop when it is above the inspection (15-13).
        // handOffToNotice: the policyholder wants to report a claim, and the notice agent takes the conversation
        // (15-05).
        // The tools of the servers of the Aurora come through the MCP client, with the description and the schema of
        // each server word for word (ADR 0009, decision 3; 12-02). The model gets the ones on the list of the agent.
        builder.defaultToolCallbacks(new AgentTools(
                List.of(ToolCallbacks.from(
                        SessionRecallTools.builder(sessions).build(),
                        new RepairTools(authorizeRepair),
                        new DocumentTools(documents),
                        new RepairShopTools(shopEstimates),
                        new HandoffTools(handoffs))),
                serverTools,
                Set.copyOf(tools),
                Set.copyOf(required)));
        // RN14: each turn adds what it spent to its conversation, every round of the tool loop counted (08-07); it is
        // measured, and the turn that spends the budget is counted and logged (16-08).
        // T17: an answer that repeats the system prompt or the instruction of a tool is held (14-11).
        builder.defaultAdvisors(
                new TokenUsageAdvisor(tokens, new TokenBudget(tokenBudget), registry),
                new OutputGuardrailAdvisor(new OutputGuardrail()));
        return new ChatClientAssistantModel(
                builder,
                systemPrompt,
                SessionAdvisors.builder(sessions).compaction(trigger, strategy).sessionIdInToolContext(true),
                // RN02: a call that waits for an adjuster is answered in the session, for the next turn (08-10), and
                // asked of the adjuster in the back office, where it outlives a restart (15-09).
                new SessionPausedCalls(sessions).andThen(new AdjusterRequests(authorizeRepair, sessions)));
    }

    // The shop of the connection repair-shop, asked by the code of the assistant through the MCP client (12-03). RN15:
    // only the tools whose hash was approved at accreditation, in aurora.assistance.partners.repair-shop (14-08).
    // RN15 (lesson 15-13): the estimate above the inspection is revised by the agent of the shop, over A2A, with the
    // inspection as the ceiling. The deadline is the Aurora's: the policyholder does not wait for the shop.
    @Bean
    ShopEstimates shopEstimates(
            RepairShop repairShop,
            ConversationClaims conversations,
            ClaimCases claims,
            Environment environment,
            @Value("${aurora.assistance.negotiation.repair-shop.url}") String url,
            @Value("${aurora.assistance.negotiation.repair-shop.scope}") String scope,
            @Value("${aurora.assistance.negotiation.repair-shop.timeout}") Duration timeout,
            @Value("${aurora.assistance.negotiation.repair-shop.interval}") Duration interval) {
        // The token of the Aurora for the agent of the shop, with the shop as the resource (15-14).
        PartnerAgentToken token = new PartnerAgentToken(
                environment.getRequiredProperty("aurora.assistance.auth.issuer"),
                environment.getRequiredProperty("aurora.assistance.auth.client-secret"),
                "repair-shop-agent",
                scope,
                url);
        return new ShopEstimates(
                repairShop, new A2aShopNegotiation(url, token, timeout, interval), conversations, claims);
    }

    @Bean
    RepairShop repairShop(List<SyncModernMcpConnection> connections, Environment environment, JsonMapper json) {
        McpSyncClient client = connection(connections, "repair-shop").client();
        Map<String, String> approved = Binder.get(environment)
                .bind("aurora.assistance.partners.repair-shop", Bindable.mapOf(String.class, String.class))
                .orElse(Map.of());
        return new McpRepairShop(client, PartnerToolCatalog.of("repair-shop", approved, client), json);
    }

    private static SyncModernMcpConnection connection(List<SyncModernMcpConnection> connections, String name) {
        return connections.stream()
                .filter(connection -> connection.info().name().equals(name))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No MCP connection named " + name));
    }

    // The token of each server of the Aurora (lesson 13-10): the scopes by the name of the connection, the resource by
    // its address, the url and the endpoint the transport uses. The secret comes from the environment, with no default.
    @Bean
    AuroraServerTokens auroraServerTokens(Environment environment, McpStreamableHttpClientProperties connections) {
        Map<String, String> scopes = Binder.get(environment)
                .bind("aurora.assistance.auth.scopes", Bindable.mapOf(String.class, String.class))
                .orElseThrow(() -> new IllegalStateException("aurora.assistance.auth.scopes is missing"));
        Map<String, String> resources = new HashMap<>();
        scopes.keySet().forEach(name -> {
            ConnectionParameters connection = connections.getConnections().get(name);
            if (connection == null) {
                throw new IllegalStateException("No MCP connection named " + name);
            }
            String endpoint = connection.endpoint();
            resources.put(name, connection.url() + (endpoint == null || endpoint.isBlank() ? "/mcp" : endpoint));
        });
        return new AuroraServerTokens(
                environment.getRequiredProperty("aurora.assistance.auth.issuer"),
                environment.getRequiredProperty("aurora.assistance.auth.client-secret"),
                scopes,
                resources);
    }

    // Lesson 14-10: the policyholder of each call, for AuroraServerTokens to trade their token for one in their name.
    @Bean
    McpClientCustomizer<McpClient.SyncBuilder> policyholderOfTheCall(AuroraServerTokens tokens) {
        return tokens.policyholderOfTheCall();
    }

    // RN15: only the servers of the Aurora give tools to the model, and a connection is of the Aurora by its name. The
    // partners are called by the code of the assistant, through the anticorruption layer of adapters.partners: a new
    // connection of a partner stays out of the model with no line here (lesson 12-03).
    @Bean
    McpModernToolFilter auroraServersOnly() {
        return (connection, tool) -> connection.name().startsWith("aurora-");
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

    // The repair estimates are in the claims API of the back office, asked over HTTP (D55): the claims server keeps
    // estimates of its own until they share a store (D76).
    @Bean
    RepairEstimates repairEstimates(
            RestClient.Builder builder, @Value("${aurora.assistance.claims-api-url}") String claimsApiUrl) {
        return new HttpRepairEstimates(builder.baseUrl(claimsApiUrl).build());
    }

    // The notices go to the same claims API, with the key of the conversation (RN10; lesson 12-06).
    @Bean
    ClaimNotices claimNotices(
            RestClient.Builder builder, @Value("${aurora.assistance.claims-api-url}") String claimsApiUrl) {
        return new HttpClaimNotices(builder.baseUrl(claimsApiUrl).build());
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
    // needs are looked up when the manager is created, and the port when a call ends. A tool the agent does not have is
    // answered to the model as a problem, and runs nothing (lesson 12-08).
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
                                new UnknownToolCalls(new ToolCallLimitProblems(manager)),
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
        return new AnswerQuestion(model, tokens, new TokenBudget(tokenBudget), new InputGuardrail());
    }

    // The inspection of a claim, in the same claims API (RN07; lesson 12-07; D82).
    @Bean
    ClaimInspections claimInspections(
            RestClient.Builder builder, @Value("${aurora.assistance.claims-api-url}") String claimsApiUrl) {
        return new HttpClaimInspections(builder.baseUrl(claimsApiUrl).build());
    }

    // The claims the coordinator analyzes, read from the same claims API (lesson 15-03).
    @Bean
    ClaimCases claimCases(
            RestClient.Builder builder, @Value("${aurora.assistance.claims-api-url}") String claimsApiUrl) {
        return new HttpClaimCases(builder.baseUrl(claimsApiUrl).build());
    }

    // The coordinator and its four specialists (lesson 15-04; D112). Coverage and inspection are agents, each with its
    // prompt and only the tools of its part, all of them required: with a server out of reach, the specialist does not
    // answer, and the analysis stops. Fraud (RN16) and assistance are rules, behind the same door. The parts that need
    // nothing are asked at the same time, on virtual threads, within the time of the analysis (lesson 15-06).
    @Bean
    AnalyzeClaim analyzeClaim(
            ClaimCases claims,
            ChatClient.Builder builder,
            SyncMcpToolCallbackProvider serverTools,
            @Value("${aurora.assistance.specialists.coverage.prompt}") Resource coveragePrompt,
            @Value("${aurora.assistance.specialists.coverage.tools}") List<String> coverageTools,
            @Value("${aurora.assistance.specialists.inspection.prompt}") Resource inspectionPrompt,
            @Value("${aurora.assistance.specialists.inspection.tools}") List<String> inspectionTools,
            @Value("${aurora.assistance.specialists.timeout}") Duration timeout) {
        return new AnalyzeClaim(
                claims,
                List.of(
                        new ChatClientSpecialist(
                                ClaimPart.COVERAGE,
                                builder.clone(),
                                coveragePrompt,
                                new AgentTools(
                                        List.of(), serverTools, Set.copyOf(coverageTools), Set.copyOf(coverageTools))),
                        new ChatClientSpecialist(
                                ClaimPart.INSPECTION,
                                builder.clone(),
                                inspectionPrompt,
                                new AgentTools(
                                        List.of(),
                                        serverTools,
                                        Set.copyOf(inspectionTools),
                                        Set.copyOf(inspectionTools))),
                        new ReviewReasonsSpecialist(),
                        new VehicleConditionSpecialist()),
                timeout);
    }

    // The handoffs the models ask for in a turn, until the use case takes them (lesson 15-05).
    @Bean
    Handoffs handoffs() {
        return new Handoffs();
    }

    // The agent a conversation was handed to, in its session, like its claim (lesson 15-05).
    @Bean
    ConversationAgents conversationAgents(SessionService sessions) {
        return new SessionConversationAgents(sessions);
    }

    // A conversation of the policyholder starts with the assistant, and goes to the notice agent when the policyholder
    // reports a claim; a question in the middle of the notice is answered by the assistant, and the notice agent keeps
    // the conversation until the notice is reported (lesson 15-05; D113).
    @Bean
    AttendConversation attendConversation(
            ReportClaimByConversation noticeAgent,
            AnswerQuestion assistant,
            ChatClientAssistantModel assistantModel,
            ConversationTokens tokens,
            @Value("${aurora.assistance.conversation.token-budget}") int tokenBudget,
            ConversationAgents agents,
            ConversationClaims claims,
            Handoffs handoffs) {
        // The consultant is the assistant, with its guardrails and the budget of RN14, keeping only its answer.
        AnswerQuestion consultant = new AnswerQuestion(
                assistantModel.consultation(), tokens, new TokenBudget(tokenBudget), new InputGuardrail());
        return new AttendConversation(
                noticeAgent, assistant, consultant, AgentName.ASSISTANT, agents, claims, handoffs);
    }

    // RF03: the claim of a conversation, in its session, for the weeks the conversation lasts (lesson 12-07).
    @Bean
    ConversationClaims conversationClaims(SessionService sessions) {
        return new SessionConversationClaims(sessions);
    }

    @Bean
    NoticeReceipts noticeReceipts() {
        return new NoticeReceipts();
    }

    // The notice agent (lesson 12-06; D80): its own prompt, its own list of tools and the same sessions. The
    // conversation is the model's; the notice is one tool, and what comes after it is the claims context's. The
    // receipt is the code's.
    @Bean
    ReportClaimByConversation noticeAgent(
            ChatClient.Builder builder,
            @Value("${aurora.assistance.notice-agent-prompt}") Resource prompt,
            Clock clock,
            SessionService sessions,
            CompactionTrigger trigger,
            CompactionStrategy strategy,
            SyncMcpToolCallbackProvider serverTools,
            @Value("${aurora.assistance.agents.notice.tools}") List<String> tools,
            @Value("${aurora.assistance.agents.notice.required:}") List<String> required,
            ClaimNotices notices,
            ClaimInspections inspections,
            ConversationClaims claims,
            NoticeReceipts receipts,
            ConversationTokens tokens,
            @Value("${aurora.assistance.conversation.token-budget}") int tokenBudget,
            MeterRegistry registry,
            Handoffs handoffs) {
        // handOffToAssistant: a question is not a notice, and the assistant takes the conversation (15-05).
        builder.defaultToolCallbacks(new AgentTools(
                List.of(ToolCallbacks.from(
                        new NoticeTools(notices, claims, receipts, clock),
                        new InspectionTools(claims, inspections, receipts),
                        new HandoffTools(handoffs))),
                serverTools,
                Set.copyOf(tools),
                Set.copyOf(required)));
        builder.defaultAdvisors(
                new TokenUsageAdvisor(tokens, new TokenBudget(tokenBudget), registry),
                new OutputGuardrailAdvisor(new OutputGuardrail()));
        AssistantModel model = new ChatClientAssistantModel(
                builder,
                new SystemPrompt(prompt, clock),
                SessionAdvisors.builder(sessions).compaction(trigger, strategy).sessionIdInToolContext(true));
        return new ReportClaimByConversation(
                new AnswerQuestion(model, tokens, new TokenBudget(tokenBudget), new InputGuardrail()), receipts);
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
