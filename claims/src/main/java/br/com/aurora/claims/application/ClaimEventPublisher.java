package br.com.aurora.claims.application;

/** Port: where the claim events go, after the claim is saved. */
public interface ClaimEventPublisher {

    void publish(PublishedEvent event);
}
