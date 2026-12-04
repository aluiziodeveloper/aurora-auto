package br.com.aurora.mcpsecurity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * RN03 on the MCP servers (lesson 13-08): who reads the data of a policy, as the token of the request says. The
 * policyholder reads their own; the clients of the Aurora read all; anyone else, nothing that has an owner.
 */
class McpCallersTest {

    final McpCallers callers = new McpCallers(List.of("aurora-assistance", "aurora-adjuster"));

    @AfterEach
    void noOneCalls() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aPolicyholderReadsOnlyTheirPolicy() {
        calling("maria", Map.of("policy_number", "AUR-2026-000123"));

        assertThat(callers.mayReadPolicy("AUR-2026-000123")).isTrue();
        assertThat(callers.mayReadPolicy("AUR-2026-000124")).isFalse();
    }

    @Test
    void aClientOfTheAuroraReadsAnyPolicy() {
        calling("aurora-assistance", Map.of());

        assertThat(callers.mayReadPolicy("AUR-2026-000124")).isTrue();
    }

    // The shop of INC-13: which claims are its work is not known yet (module 15); until then, none.
    @Test
    void anyOtherClientReadsNoPolicy() {
        calling("oficina-centro", Map.of());

        assertThat(callers.mayReadPolicy("AUR-2026-000123")).isFalse();
    }

    // A user named as a client of the Aurora is still a policyholder: the policy in the token decides first.
    @Test
    void aPolicyholderNamedAsAClientOfTheAuroraIsStillAPolicyholder() {
        calling("aurora-assistance", Map.of("policy_number", "AUR-2026-000123"));

        assertThat(callers.mayReadPolicy("AUR-2026-000124")).isFalse();
    }

    @Test
    void withNoTokenNobodyReads() {
        assertThat(callers.mayReadPolicy("AUR-2026-000123")).isFalse();
    }

    private static void calling(String subject, Map<String, Object> claims) {
        Jwt.Builder jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        claims.forEach(jwt::claim);
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt.build()));
    }
}
