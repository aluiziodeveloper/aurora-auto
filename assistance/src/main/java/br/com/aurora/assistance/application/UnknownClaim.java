package br.com.aurora.assistance.application;

import java.util.UUID;

/** The claims context does not know the claim. */
public class UnknownClaim extends RuntimeException {

    public UnknownClaim(UUID id) {
        super("no claim " + id);
    }
}
