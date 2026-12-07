package br.com.aurora.inspectionserver;

import br.com.aurora.inspection.adapters.mcp.InspectionTools;
import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.application.InspectionQueries;
import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.mcpsecurity.McpCallers;
import br.com.aurora.mcpsecurity.McpResourceServer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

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
}
