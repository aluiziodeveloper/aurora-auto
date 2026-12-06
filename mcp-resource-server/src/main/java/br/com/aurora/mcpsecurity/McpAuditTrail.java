package br.com.aurora.mcpsecurity;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * RN13 and T07 on the MCP servers (lesson 16-07): each call the server serves leaves a line in the table mcp_call of
 * its database. Who: the subject of the token, and the actor when someone acts for them (RFC 8693, lesson 14-10). What:
 * the method and the name of the tool, resource or prompt. When, and with the scopes of the token. The result: the
 * status of the answer, written when the chain returns: the client may already have the answer, and for a moment the
 * line has no status (lesson 16-08).
 *
 * <p>The line is written after Spring Security let the request in and before the tool runs: a call that never ends, or
 * a server that dies in the middle, leaves a line with no status (INC-15, INC-16). With no line, no call: a database out
 * of reach refuses the call. The arguments stay out, as they carry what the policyholder wrote (RNF03); so do the
 * requests Spring Security refused, which never reach a tool.
 */
public final class McpAuditTrail {

    private final JdbcClient database;
    private final String server;

    McpAuditTrail(DataSource dataSource, String server) {
        new ResourceDatabasePopulator(new ClassPathResource("br/com/aurora/mcpsecurity/mcp-call.sql"))
                .execute(dataSource);
        this.database = JdbcClient.create(dataSource);
        this.server = server;
    }

    /** The filter that writes the trail, at the end of the chain of Spring Security. */
    Filter filter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                String method = request.getHeader("Mcp-Method");
                String name = request.getHeader("Mcp-Name");
                if (method == null
                        || name == null
                        || !McpScopes.NAMED.contains(method)
                        || !(SecurityContextHolder.getContext().getAuthentication()
                                instanceof JwtAuthenticationToken token)) {
                    chain.doFilter(request, response);
                    return;
                }
                long call = opened(method, name, token);
                int status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
                try {
                    chain.doFilter(request, response);
                    status = response.getStatus();
                } finally {
                    closed(call, status);
                }
            }
        };
    }

    private long opened(String method, String name, JwtAuthenticationToken token) {
        Jwt jwt = token.getToken();
        KeyHolder key = new GeneratedKeyHolder();
        // A list, as the actor is null for a token in the caller's own name.
        List<@Nullable Object> line = new ArrayList<>();
        line.add(server);
        line.add(method);
        line.add(name);
        line.add(Objects.requireNonNull(jwt.getSubject(), "a token with no subject"));
        line.add(actorOf(jwt));
        line.add(token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                // Spring Security 7 adds the factor of the authentication, FACTOR_BEARER: not a scope.
                .filter(authority -> authority != null && authority.startsWith("SCOPE_"))
                .map(authority -> authority.substring("SCOPE_".length()))
                .sorted()
                .collect(Collectors.joining(" ")));
        line.add(OffsetDateTime.now(ZoneOffset.UTC));
        database.sql("INSERT INTO mcp_call (server, method, name, subject, actor, scopes, called_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?)")
                .params(line)
                .update(key, "id");
        return Objects.requireNonNull(key.getKey()).longValue();
    }

    private void closed(long call, int status) {
        database.sql("UPDATE mcp_call SET status = ? WHERE id = ?")
                .params(status, call)
                .update();
    }

    // Who acted for the subject: the sub of the act claim of a traded token (RFC 8693, section 4.1).
    private static @Nullable String actorOf(Jwt jwt) {
        Map<String, Object> act = jwt.getClaimAsMap("act");
        return act == null || act.get("sub") == null ? null : String.valueOf(act.get("sub"));
    }
}
