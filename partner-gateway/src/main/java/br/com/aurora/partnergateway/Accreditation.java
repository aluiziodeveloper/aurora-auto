package br.com.aurora.partnergateway;

import java.util.List;
import java.util.Set;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * What the Aurora may ask an accredited partner (RN15): its catalog, and a call only to an accredited tool. The MCP spec
 * of 2026-07-28 mirrors the method and the name in headers for intermediaries like this one, and the server refuses a
 * header that differs from the body; an older version does not check them, and stops here.
 */
final class Accreditation implements HandlerFilterFunction<ServerResponse, ServerResponse> {

    private static final Log log = LogFactory.getLog(Accreditation.class);

    // The versions whose servers check the headers against the body.
    static final Set<String> VERSIONS = Set.of("2026-07-28");

    private final String partner;
    private final Set<String> tools;

    Accreditation(String partner, List<String> tools) {
        this.partner = partner;
        this.tools = Set.copyOf(tools);
    }

    @Override
    public ServerResponse filter(ServerRequest request, HandlerFunction<ServerResponse> next) throws Exception {
        String version = request.headers().firstHeader("MCP-Protocol-Version");
        if (version == null || !VERSIONS.contains(version)) {
            return refuse(HttpStatus.BAD_REQUEST, "the MCP version " + version + " does not check its headers");
        }
        String method = request.headers().firstHeader("Mcp-Method");
        @Nullable String name = request.headers().firstHeader("Mcp-Name");
        if ("tools/list".equals(method) || ("tools/call".equals(method) && tools.contains(name))) {
            if (log.isDebugEnabled()) {
                log.debug("Passed for " + partner + ": " + method + (name == null ? "" : " " + name) + ".");
            }
            return next.handle(request);
        }
        return refuse(HttpStatus.FORBIDDEN, method + (name == null ? "" : " " + name) + " is not accredited");
    }

    private ServerResponse refuse(HttpStatus status, String reason) {
        log.warn("Refused for " + partner + ": " + reason + ".");
        return ServerResponse.status(status).body(reason);
    }
}
