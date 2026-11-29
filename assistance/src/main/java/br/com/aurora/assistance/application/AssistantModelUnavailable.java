package br.com.aurora.assistance.application;

/** The model could not be reached, after whatever retries its adapter makes. */
public class AssistantModelUnavailable extends RuntimeException {

    public AssistantModelUnavailable(Throwable cause) {
        super("the assistant model is unavailable", cause);
    }
}
