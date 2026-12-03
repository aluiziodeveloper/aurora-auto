package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.DocumentAnswer;
import java.util.Optional;

/**
 * Port: the general conditions of the Aurora and the SUSEP regulations, asked a question. Empty when they do not
 * answer it.
 */
public interface AuroraDocuments {

    Optional<DocumentAnswer> answer(String question);
}
