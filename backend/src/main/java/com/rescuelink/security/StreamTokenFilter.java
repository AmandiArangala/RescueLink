package com.rescuelink.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;

/**
 * Keeps login tokens out of URLs.
 *
 * <ul>
 *   <li>A token passed in the URL ({@code ?access_token=}) is accepted only on
 *       {@code GET /events} and only if it is a short-lived stream token
 *       ({@link JwtTokenService#issueStreamToken}); a full login token in a URL
 *       is refused, since URLs end up in logs and browser history.</li>
 *   <li>A stream token is refused everywhere except the event stream, so one
 *       copied out of a log cannot be used to call the API.</li>
 * </ul>
 */
public class StreamTokenFilter extends OncePerRequestFilter {

    static final String QUERY_PARAMETER = "access_token";

    /** The SSE stream, the only place a URL token is resolved. */
    static boolean isEventStream(HttpServletRequest request) {
        return "GET".equalsIgnoreCase(request.getMethod()) && "/events".equals(RequestPaths.pathOf(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            boolean streamToken = JwtTokenService.isStreamToken(jwt);
            boolean fromUrl = request.getParameter(QUERY_PARAMETER) != null;
            if (streamToken && !isEventStream(request)) {
                reject(response, "This token can only open the live event stream");
                return;
            }
            if (fromUrl && !streamToken) {
                reject(response, "Use a stream token (POST /auth/stream-token) in the URL, not a login token");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletResponse response, String message) throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"UNAUTHORIZED\",\"message\":\"" + message
                + "\",\"details\":[],\"timestamp\":\"" + Instant.now() + "\"}");
    }
}
