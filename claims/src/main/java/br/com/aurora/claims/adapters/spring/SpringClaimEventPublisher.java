package br.com.aurora.claims.adapters.spring;

import br.com.aurora.claims.application.ClaimEventPublisher;
import br.com.aurora.claims.application.PublishedEvent;
import org.springframework.context.ApplicationEventPublisher;

/** Adapter: the events of the claims context, delivered by Spring to whoever listens. */
final class SpringClaimEventPublisher implements ClaimEventPublisher {

    private final ApplicationEventPublisher publisher;

    SpringClaimEventPublisher(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public void publish(PublishedEvent event) {
        publisher.publishEvent(event);
    }
}
