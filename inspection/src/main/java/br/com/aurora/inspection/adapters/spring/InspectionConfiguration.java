package br.com.aurora.inspection.adapters.spring;

import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.application.CompleteInspection;
import br.com.aurora.inspection.application.InspectionQueries;
import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.inspection.application.ScheduleInspection;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The inspection context as beans. The inspections stay in memory until the context gets a database of its own. */
@Configuration(proxyBeanMethods = false)
class InspectionConfiguration {

    @Bean
    InMemoryInspectionRepository inspectionRepository() {
        return new InMemoryInspectionRepository();
    }

    @Bean
    ScheduleInspection scheduleInspection(InspectionRepository inspections) {
        return new ScheduleInspection(inspections);
    }

    @Bean
    CompleteInspection completeInspection(InspectionRepository inspections, ApplicationEventPublisher publisher) {
        return new CompleteInspection(inspections, new SpringInspectionEvents(publisher));
    }

    @Bean
    InspectionQueries inspectionQueries(InspectionRepository inspections) {
        return new InspectionQueries(inspections);
    }
}
