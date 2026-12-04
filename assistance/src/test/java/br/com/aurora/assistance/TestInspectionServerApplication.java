package br.com.aurora.assistance;

import br.com.aurora.inspection.adapters.mcp.InspectionTools;
import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.application.InspectionQueries;
import br.com.aurora.inspection.application.InspectionRepository;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;

/** The application of the inspection server that TestAuroraServers starts: the beans of InspectionServerApplication. */
@EnableAutoConfiguration
class TestInspectionServerApplication {

    @Bean
    InspectionRepository inspectionRepository() {
        return new InMemoryInspectionRepository();
    }

    @Bean
    InspectionTools inspectionTools(InspectionRepository inspections) {
        return new InspectionTools(new InspectionQueries(inspections), policyNumber -> true);
    }
}
