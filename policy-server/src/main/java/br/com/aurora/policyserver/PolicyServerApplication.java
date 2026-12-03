package br.com.aurora.policyserver;

import br.com.aurora.policy.adapters.mcp.PolicyTools;
import br.com.aurora.policy.application.PolicyQueries;
import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * The policy server of Aurora: the policy context, and its tools over MCP. An application of its own, because one
 * Spring AI application serves one MCP endpoint, and because the policy team deploys it when it wants (ADR 0009). It
 * scans the beans of the context (adapters.spring) and declares the tools, which the back office does not serve.
 */
@SpringBootApplication(scanBasePackages = {"br.com.aurora.policyserver", "br.com.aurora.policy.adapters.spring"})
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
    PolicyTools policyTools(PolicyQueries policies, Clock clock) {
        return new PolicyTools(policies, clock);
    }
}
