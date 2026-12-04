package br.com.aurora.inspectionserver;

import br.com.aurora.inspection.adapters.mcp.InspectionTools;
import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.application.InspectionQueries;
import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.mcpsecurity.McpCallers;
import br.com.aurora.mcpsecurity.McpResourceServer;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

/**
 * The inspection server of Aurora: the progress of an inspection over MCP. An application of its own (ADR 0009). It
 * declares only what its tool needs (D68): the configuration of the context also reads damage photos with a language
 * model, which this server does not serve.
 */
@SpringBootApplication
@Import(McpResourceServer.class)
public class InspectionServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(InspectionServerApplication.class, args);
    }

    @Bean
    InspectionRepository inspectionRepository() {
        return new InMemoryInspectionRepository();
    }

    // The annotation scanner of the starter publishes each @McpTool method of the beans.
    @Bean
    InspectionTools inspectionTools(InspectionRepository inspections, McpCallers callers) {
        return new InspectionTools(new InspectionQueries(inspections), callers::mayReadPolicy);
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
