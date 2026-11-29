package br.com.aurora.inspection.adapters.spring;

import br.com.aurora.inspection.application.InspectionCompleted;
import br.com.aurora.inspection.application.InspectionEvents;
import org.springframework.context.ApplicationEventPublisher;

/** Adapter: the events of the inspection context, delivered by Spring to the listeners of the other modules. */
final class SpringInspectionEvents implements InspectionEvents {

    private final ApplicationEventPublisher publisher;

    SpringInspectionEvents(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(InspectionCompleted event) {
        publisher.publishEvent(event);
    }
}
