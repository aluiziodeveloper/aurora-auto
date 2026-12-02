package br.com.aurora.knowledge.domain;

/** The text of one page of a document, as a reader extracted it. */
public record Page(int number, String text) {

    public Page {
        if (number < 1) {
            throw new IllegalArgumentException("pages count from 1: " + number);
        }
    }
}
