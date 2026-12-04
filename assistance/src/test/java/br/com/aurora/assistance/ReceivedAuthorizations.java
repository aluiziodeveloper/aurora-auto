package br.com.aurora.assistance;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * What a server of the tests received in the Authorization header of each request, or "none" (lesson 13-10). The
 * servers of the tests do not check tokens: the servers of module 13 do. Here the question is what the assistant sends,
 * and to whom.
 */
public class ReceivedAuthorizations extends OncePerRequestFilter {

    private final List<String> received = new CopyOnWriteArrayList<>();

    public List<String> received() {
        return List.copyOf(received);
    }

    public void clear() {
        received.clear();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        received.add(authorization == null ? "none" : authorization);
        chain.doFilter(request, response);
    }
}
