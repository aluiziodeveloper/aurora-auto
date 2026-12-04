package br.com.aurora.assistance;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.modern.client.SyncModernMcpConnection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Not part of the build: the assistant against the real servers of module 13, the authorization server on port 9000
 * and the policy server on 8081, a resource server for http://localhost:8081/mcp. Run with -Dtest=ServerTokensCheck,
 * -Dsurefire.failIfNoSpecifiedTests=false, and AURORA_AUTH_ISSUER and AURORA_ASSISTANCE_CLIENT_SECRET in the
 * environment (lesson 13-10).
 */
@SpringBootTest
class ServerTokensCheck {

    @Autowired
    List<SyncModernMcpConnection> connections;

    @Test
    void thePolicyServerListsItsToolsToTheAssistant() {
        SyncModernMcpConnection policy = connections.stream()
                .filter(connection -> connection.info().name().equals("aurora-policy"))
                .findFirst()
                .orElseThrow();
        try {
            System.out.println("aurora-policy: "
                    + policy.client().listTools().list().tools().stream()
                            .map(tool -> tool.name())
                            .toList());
        } catch (RuntimeException refused) {
            Throwable cause = refused;
            while (cause.getCause() != null) {
                System.out.println("aurora-policy: " + cause.getMessage());
                cause = cause.getCause();
            }
            System.out.println("aurora-policy: " + cause.getMessage());
        }
    }
}
