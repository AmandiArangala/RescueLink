package com.rescuelink.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Login-based access control (replaces trusting client-sent role headers).
 *
 * <ul>
 *   <li>Public: submitting a report, its form options, login, health and
 *       the footer's SSE test stream.</li>
 *   <li>DISPATCHER: reports, assignments, ambulances.</li>
 *   <li>OPERATOR: only {@code /operator/{ambulanceId}/**} for their own ambulance.</li>
 *   <li>Any signed-in user: the SSE stream and {@code /auth/me}.</li>
 * </ul>
 *
 * <p>Paths are relative to the {@code /api} context path. Clients send
 * {@code Authorization: Bearer <token>}; the SSE stream (EventSource cannot set
 * headers) passes a 60-second stream token ({@code POST /auth/stream-token}) as
 * {@code ?access_token=} instead; see {@link StreamTokenFilter}.</p>
 */
@Configuration
public class SecurityConfig {

    private static final String DISPATCHER = "DISPATCHER";
    private static final String OPERATOR = "OPERATOR";

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtTokenService tokens,
            @Value("${rescuelink.reports.max-per-client:10}") int maxReportsPerClient,
            @Value("${rescuelink.reports.rate-window:10m}") Duration reportRateWindow)
            throws Exception {
        // Tokens come from the Authorization header, except on the SSE stream
        // (EventSource cannot set headers), which may pass ?access_token=.
        // StreamTokenFilter then requires that URL token to be a short-lived
        // stream token, and refuses stream tokens anywhere else.
        DefaultBearerTokenResolver headerTokens = new DefaultBearerTokenResolver();
        DefaultBearerTokenResolver streamTokens = new DefaultBearerTokenResolver();
        streamTokens.setAllowUriQueryParameter(true);
        BearerTokenResolver bearerTokens = request -> StreamTokenFilter.isEventStream(request)
                ? streamTokens.resolve(request)
                : headerTokens.resolve(request);

        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(auth -> auth
                        // SSE streams continue on async dispatches; errors render on /error.
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/health").permitAll()
                        // Footer system check: sends one test event and closes, no data.
                        .requestMatchers(HttpMethod.GET, "/events/test").permitAll()
                        .requestMatchers(HttpMethod.GET, "/reports/form-options").permitAll()
                        .requestMatchers(HttpMethod.POST, "/reports").permitAll()
                        // Anonymous reporters follow their own report via its tracking token.
                        .requestMatchers(HttpMethod.GET, "/reports/track/**").permitAll()
                        // ...or find their report from another device (reference + phone, rate-limited).
                        .requestMatchers(HttpMethod.POST, "/reports/track/lookup").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/reports/**", "/assignments/**", "/ambulances/**", "/simulators/**")
                                .hasRole(DISPATCHER)
                        .requestMatchers("/operator/{ambulanceId}/**").access(ownAmbulanceOnly())
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .bearerTokenResolver(bearerTokens)
                        .jwt(jwt -> jwt
                                .decoder(tokens.decoder())
                                .jwtAuthenticationConverter(roleConverter()))
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(response, HttpServletResponse.SC_UNAUTHORIZED,
                                        "UNAUTHORIZED", "Sign in to continue"))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(response, HttpServletResponse.SC_FORBIDDEN,
                                        "FORBIDDEN_ROLE", "Your account cannot use this feature")))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(response, HttpServletResponse.SC_UNAUTHORIZED,
                                        "UNAUTHORIZED", "Sign in to continue"))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(response, HttpServletResponse.SC_FORBIDDEN,
                                        "FORBIDDEN_ROLE", "Your account cannot use this feature")))
                .addFilterAfter(new RoleHeaderBridgeFilter(), BearerTokenAuthenticationFilter.class)
                .addFilterAfter(new StreamTokenFilter(), RoleHeaderBridgeFilter.class)
                // Public report submission: cap per client so the queue cannot be flooded.
                .addFilterBefore(new ReportRateLimitFilter(maxReportsPerClient, reportRateWindow),
                        BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${rescuelink.cors.allowed-origins}") String[] allowedOrigins) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(allowedOrigins));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Content-Type", "Authorization", "X-Role", "X-Ambulance-Id"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    /** Maps the token's {@code role} claim to {@code ROLE_DISPATCHER} / {@code ROLE_OPERATOR}. */
    private static JwtAuthenticationConverter roleConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(JwtTokenService.CLAIM_ROLE);
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    /** An operator may only act for the ambulance their account is bound to. */
    static AuthorizationManager<RequestAuthorizationContext> ownAmbulanceOnly() {
        return (authentication, context) -> {
            Authentication auth = authentication.get();
            boolean allowed = auth != null
                    && auth.isAuthenticated()
                    && auth.getPrincipal() instanceof Jwt jwt
                    && OPERATOR.equals(jwt.getClaimAsString(JwtTokenService.CLAIM_ROLE))
                    && Objects.equals(jwt.getClaimAsString(JwtTokenService.CLAIM_AMBULANCE_ID),
                            context.getVariables().get("ambulanceId"));
            return new AuthorizationDecision(allowed);
        };
    }

    /** Same shape as {@code ApiErrorResponse} (api-contract section 10). */
    private static void writeError(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"" + code + "\",\"message\":\"" + message
                + "\",\"details\":[],\"timestamp\":\"" + Instant.now() + "\"}");
    }
}
