package br.com.aurora.inspection.adapters.spring;

import br.com.aurora.inspection.adapters.memory.InMemoryInspectionRepository;
import br.com.aurora.inspection.adapters.springai.ChatClientDamagePhotoReader;
import br.com.aurora.inspection.application.CompleteInspection;
import br.com.aurora.inspection.application.DamagePhotoReader;
import br.com.aurora.inspection.application.DraftDamageReport;
import br.com.aurora.inspection.application.InspectionQueries;
import br.com.aurora.inspection.application.InspectionRepository;
import br.com.aurora.inspection.application.ScheduleInspection;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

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

    @Bean
    DamagePhotoReader damagePhotoReader(
            ChatClient.Builder builder, @Value("${aurora.inspection.damage-photo-prompt}") Resource prompt) {
        return new ChatClientDamagePhotoReader(builder, prompt);
    }

    @Bean
    DraftDamageReport draftDamageReport(InspectionRepository inspections, DamagePhotoReader reader) {
        return new DraftDamageReport(inspections, reader);
    }
}
