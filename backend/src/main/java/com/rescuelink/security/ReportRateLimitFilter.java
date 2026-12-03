package com.rescuelink.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Limits the public write endpoints per client address, each counted on its own:
 * <ul>
 *   <li>{@code POST /reports}: without a limit anyone could flood the dispatch queue;</li>
 *   <li>{@code POST /reports/track/lookup}: stops guessing reference + phone pairs.</li>
 * </ul>
 * Sliding window per remote address, kept in memory.
 *
 * <p>Configured by {@code rescuelink.reports.max-per-client} (0 turns the limit
 * off) and {@code rescuelink.reports.rate-window}. The remote address is used
 * as-is: {@code X-Forwarded-For} is not trusted, because a client could set it.</p>
 */
public class ReportRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ReportRateLimitFilter.class);
    /** Drop idle clients' history once the map grows past this many entries. */
    private static final int CLEANUP_THRESHOLD = 1_000;

    private final int maxPerClient;
    private final long windowMillis;
    private final LongSupplier clock;
    private final Map<String, Deque<Long>> recent = new ConcurrentHashMap<>();

    public ReportRateLimitFilter(int maxPerClient, Duration window) {
        this(maxPerClient, window, System::currentTimeMillis);
    }

    ReportRateLimitFilter(int maxPerClient, Duration window, LongSupplier clock) {
        this.maxPerClient = maxPerClient;
        this.windowMillis = window.toMillis();
        this.clock = clock;
    }

    static final String REPORTS = "/reports";
    static final String LOOKUP = "/reports/track/lookup";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = RequestPaths.pathOf(request);
        return maxPerClient <= 0
                || !"POST".equalsIgnoreCase(request.getMethod())
                || !(REPORTS.equals(path) || LOOKUP.equals(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String client = request.getRemoteAddr();
        String path = RequestPaths.pathOf(request);
        long now = clock.getAsLong();
        long retryAfterMillis = admit(path + "|" + client, now);
        if (retryAfterMillis > 0) {
            long retryAfterSeconds = Math.max(1, (retryAfterMillis + 999) / 1000);
            log.warn("Rate limit hit on {} for {} ({} per {} s)",
                    path, client, maxPerClient, windowMillis / 1000);
            String code = LOOKUP.equals(path) ? "TOO_MANY_LOOKUPS" : "TOO_MANY_REPORTS";
            String message = LOOKUP.equals(path)
                    ? "Too many attempts to find a report from this device. Try again in "
                            + retryAfterSeconds + " seconds."
                    : "Too many reports from this device. If this is a real emergency, call 1990 now. "
                            + "You can report again in " + retryAfterSeconds + " seconds.";
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"" + code + "\",\"message\":\"" + message
                    + "\",\"details\":[],\"timestamp\":\"" + Instant.now() + "\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    /** Records the attempt and returns 0, or how long to wait (ms) when over the limit. */
    long admit(String client, long now) {
        if (recent.size() > CLEANUP_THRESHOLD) {
            recent.entrySet().removeIf(entry -> {
                synchronized (entry.getValue()) {
                    Long last = entry.getValue().peekLast();
                    return last == null || now - last >= windowMillis;
                }
            });
        }
        Deque<Long> times = recent.computeIfAbsent(client, key -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() >= windowMillis) {
                times.pollFirst();
            }
            if (times.size() >= maxPerClient) {
                return windowMillis - (now - times.peekFirst());
            }
            times.addLast(now);
            return 0;
        }
    }
}
