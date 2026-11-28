package br.com.aurora.policy.adapters.memory;

import br.com.aurora.policy.application.PolicyRepository;
import br.com.aurora.policy.domain.Policy;
import br.com.aurora.policy.domain.PolicyNumber;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Adapter: the policies in memory, until the policy context gets a database. */
public final class InMemoryPolicyRepository implements PolicyRepository {

    private final Map<PolicyNumber, Policy> policies = new ConcurrentHashMap<>();

    @Override
    public Optional<Policy> find(PolicyNumber number) {
        return Optional.ofNullable(policies.get(number));
    }

    @Override
    public void save(Policy policy) {
        policies.put(policy.number(), policy);
    }
}
