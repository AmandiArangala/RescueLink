package com.rescuelink.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Bridges the verified login to the demo role headers the controllers already
 * check ({@code X-Role}, {@code X-Ambulance-Id}).
 *
 * <p>Whatever the client sent in those headers is discarded. They are replaced
 * with the role and ambulance from the signed JWT, or removed when the request
 * is anonymous, so the existing controller checks can no longer be spoofed.</p>
 *
 * <p>Registered only inside the Spring Security chain (not as a bean), after
 * bearer-token authentication.</p>
 */
public class RoleHeaderBridgeFilter extends OncePerRequestFilter {

    static final String ROLE_HEADER = "X-Role";
    static final String AMBULANCE_HEADER = "X-Ambulance-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Map<String, String> trusted = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            putIfPresent(trusted, ROLE_HEADER, jwt.getClaimAsString(JwtTokenService.CLAIM_ROLE));
            putIfPresent(trusted, AMBULANCE_HEADER, jwt.getClaimAsString(JwtTokenService.CLAIM_AMBULANCE_ID));
        }
        chain.doFilter(new TrustedHeadersRequest(request, trusted), response);
    }

    private static void putIfPresent(Map<String, String> headers, String name, String value) {
        if (value != null && !value.isBlank()) {
            headers.put(name, value);
        }
    }

    private static boolean isBridged(String name) {
        return ROLE_HEADER.equalsIgnoreCase(name) || AMBULANCE_HEADER.equalsIgnoreCase(name);
    }

    private static final class TrustedHeadersRequest extends HttpServletRequestWrapper {
        private final Map<String, String> trusted;

        TrustedHeadersRequest(HttpServletRequest request, Map<String, String> trusted) {
            super(request);
            this.trusted = trusted;
        }

        @Override
        public String getHeader(String name) {
            return isBridged(name) ? trusted.get(name) : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            if (!isBridged(name)) {
                return super.getHeaders(name);
            }
            String value = trusted.get(name);
            return value == null ? Collections.emptyEnumeration()
                    : Collections.enumeration(Collections.singletonList(value));
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            Set<String> names = new LinkedHashSet<>();
            for (String name : Collections.list(super.getHeaderNames())) {
                if (!isBridged(name)) {
                    names.add(name);
                }
            }
            names.addAll(trusted.keySet());
            return Collections.enumeration(names);
        }
    }
}
