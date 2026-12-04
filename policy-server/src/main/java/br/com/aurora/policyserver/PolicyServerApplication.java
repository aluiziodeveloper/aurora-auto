package br.com.aurora.policyserver;

import br.com.aurora.mcpsecurity.McpCallers;
import br.com.aurora.mcpsecurity.McpResourceServer;
import br.com.aurora.policy.adapters.mcp.PolicyPrompts;
import br.com.aurora.policy.adapters.mcp.PolicyResources;
import br.com.aurora.policy.adapters.mcp.PolicyTools;
import br.com.aurora.policy.application.PolicyQueries;
import java.time.Clock;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

/**
 * The policy server of Aurora: the policy context, and its tools over MCP. An application of its own, because one
 * Spring AI application serves one MCP endpoint, and because the policy team deploys it when it wants (ADR 0009). It
 * scans the beans of the context (adapters.spring) and declares the tools, which the back office does not serve.
 */
@SpringBootApplication(scanBasePackages = {"br.com.aurora.policyserver", "br.com.aurora.policy.adapters.spring"})
@Import(McpResourceServer.class)
public class PolicyServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(PolicyServerApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    // The annotation scanner of the starter publishes each @McpTool method of the beans.
    @Bean
    PolicyTools policyTools(PolicyQueries policies, Clock clock, McpCallers callers) {
        return new PolicyTools(policies, clock, callers::mayReadPolicy);
    }

    // The same scanner publishes each @McpResource method; the client of the assistant asks for them, not the model.
    @Bean
    PolicyResources policyResources(PolicyQueries policies, Clock clock, McpCallers callers) {
        return new PolicyResources(policies, clock, callers::mayReadPolicy);
    }

    // And each @McpPrompt method: a message the insured chooses in a menu of the assistant.
    @Bean
    PolicyPrompts policyPrompts() {
        return new PolicyPrompts();
    }

    // ADR 0009, decision 6 (lesson 11-07). With no variable, Spring Boot binds the placeholder as its own text, 34
    // bytes, and the server would seal with a key anyone reads in application.yaml; with an empty one, with a random
    // key of its own. The environment resolves the placeholder strictly, and an empty key is refused.
    @Bean
    InitializingBean requestStateSecretIsSet(Environment environment) {
        return () -> {
            if (environment
                    .getRequiredProperty("spring.ai.mcp.server.modern.request-state-secret")
                    .isBlank()) {
                throw new IllegalStateException(
                        "AURORA_MCP_REQUEST_STATE_SECRET is empty: every instance needs the same key");
            }
        };
    }
}
