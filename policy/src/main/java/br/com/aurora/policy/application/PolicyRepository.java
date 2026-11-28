package br.com.aurora.policy.application;

import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import java.util.Optional;

/** Port: where the policies are kept. */
public interface PolicyRepository {

    Optional<Policy> find(PolicyNumber number);

    void save(Policy policy);
}
