package br.com.aurora.assistance.adapters.spring;

import br.com.aurora.assistance.application.ToolInvocations;
import br.com.aurora.assistance.domain.ToolInvoked;
import org.springframework.context.ApplicationEventPublisher;

/** Adapter: the ToolInvoked events, delivered by Spring to whoever listens (RN13, lesson 08-11). */
final class SpringToolInvocations implements ToolInvocations {

    private final ApplicationEventPublisher publisher;

    SpringToolInvocations(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void invoked(ToolInvoked event) {
        publisher.publishEvent(event);
    }
}
