package br.com.aurora.inspection.application;

/** Port: where the inspection context tells what happened. It does not know who listens. */
public interface InspectionEvents {

    void publish(InspectionCompleted event);
}
