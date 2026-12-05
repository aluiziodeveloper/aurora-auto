package br.com.aurora.assistance.application;

import br.com.aurora.assistance.domain.ClaimCase;
import java.util.Optional;
import java.util.UUID;

/** Port: the claims of the claims context, as the coordinator reads them. */
public interface ClaimCases {

    Optional<ClaimCase> find(UUID id);
}
