package br.com.aurora.assistance.domain;

/** What the policyholder asks the assistant, in their own words. */
public record Question(String text) {

    public Question {
        if (text.isBlank()) {
            throw new IllegalArgumentException("the question is blank");
        }
    }
}
