package br.com.aurora.mcpsecurity;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.util.UriTemplate;

/**
 * The scope of each tool, resource and prompt of an MCP server (lesson 13-07), read from the Mcp-Name header before
 * anything runs. The header can be trusted because the SDK refuses a request whose header is not the name in its body
 * (-32020, lesson 10-05). A name with no scope is refused; the other methods, as tools/list, need a scope of this
 * server.
 */
final class McpScopes implements AuthorizationManager<RequestAuthorizationContext> {

    // The methods that name what they ask for, in the Mcp-Name header; the audit trail records them (16-07).
    static final Set<String> NAMED = Set.of("tools/call", "resources/read", "prompts/get");

    // The name of a tool or prompt, or the URI template of a resource, and its scope.
    private final Map<String, String> scopes;

    McpScopes(Map<String, String> scopes) {
        this.scopes = Map.copyOf(scopes);
    }

    /** The scopes that serve a request, any one of them. Empty: nothing serves it. */
    Set<String> required(HttpServletRequest request) {
        String method = request.getHeader("Mcp-Method");
        if (method == null || !NAMED.contains(method)) {
            return new TreeSet<>(scopes.values());
        }
        String name = request.getHeader("Mcp-Name");
        if (name == null) {
            return Set.of();
        }
        for (Map.Entry<String, String> scope : scopes.entrySet()) {
            if (scope.getKey().equals(name) || new UriTemplate(scope.getKey()).matches(name)) {
                return Set.of(scope.getValue());
            }
        }
        return Set.of();
    }

    @Override
    public AuthorizationResult authorize(
            Supplier<? extends @Nullable Authentication> authentication, RequestAuthorizationContext context) {
        // Not a token: no decision here, and Spring Security answers 401.
        if (!(authentication.get() instanceof JwtAuthenticationToken token)) {
            return new AuthorizationDecision(false);
        }
        Set<String> required = required(context.getRequest());
        return new AuthorizationDecision(token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority -> required.contains(authority.replaceFirst("^SCOPE_", ""))));
    }

    /** 403 with the scope the request needs, as the MCP spec asks for a scope that is missing. */
    AccessDeniedHandler insufficientScope() {
        return (request, response, denied) -> {
            String challenge = "Bearer error=\"insufficient_scope\"";
            Set<String> required = required(request);
            if (!required.isEmpty()) {
                challenge += ", scope=\"" + String.join(" ", required) + "\"";
            }
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, challenge);
            response.setStatus(403);
        };
    }
}
