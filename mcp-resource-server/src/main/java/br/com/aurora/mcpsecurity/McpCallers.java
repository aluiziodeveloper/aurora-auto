package br.com.aurora.mcpsecurity;

import java.util.Collection;
import java.util.Set;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * RN03 on the MCP servers (lesson 13-08): who calls, as the token of the request says. A policyholder, logged in with
 * the app, carries the number of their policy and reads only it; a client of the Aurora acts for the Aurora and reads
 * all; anyone else reads nothing that has an owner. Never from the arguments, which the model or the caller writes.
 */
public final class McpCallers {

    /** The claim the authorization server writes in the token of a person (lesson 13-08). */
    public static final String POLICY_NUMBER = "policy_number";

    private final Set<String> auroraClients;

    public McpCallers(Collection<String> auroraClients) {
        this.auroraClients = Set.copyOf(auroraClients);
    }

    /** Whether the caller of the current request may read the data of this policy. */
    public boolean mayReadPolicy(String policyNumber) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token)) {
            return false;
        }
        Jwt jwt = token.getToken();
        // The policy decides first: a person named as a client of the Aurora is still a policyholder.
        String own = jwt.getClaimAsString(POLICY_NUMBER);
        if (own != null) {
            return own.equals(policyNumber);
        }
        return auroraClients.contains(jwt.getSubject());
    }
}
