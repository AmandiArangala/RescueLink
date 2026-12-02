package com.rescuelink.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportRateLimitFilterTests {

    private final AtomicLong now = new AtomicLong(1_000_000L);
    private final ReportRateLimitFilter filter =
            new ReportRateLimitFilter(3, Duration.ofMinutes(10), now::get);

    private MockHttpServletResponse post(String path, String client) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api" + path);
        request.setContextPath("/api");
        request.setServletPath(path);
        request.setRemoteAddr(client);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        if (response.getStatus() == 200) {
            assertNotNull(chain.getRequest(), "an admitted request must continue down the chain");
        } else {
            assertNull(chain.getRequest(), "a rejected request must stop here");
        }
        return response;
    }

    @Test
    void allowsUpToTheLimitThenRejectsWith429() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertEquals(200, post("/reports", "10.0.0.1").getStatus());
        }
        MockHttpServletResponse rejected = post("/reports", "10.0.0.1");
        assertEquals(429, rejected.getStatus());
        assertTrue(rejected.getContentAsString().contains("TOO_MANY_REPORTS"));
        assertEquals("600", rejected.getHeader("Retry-After"));
    }

    @Test
    void countsEachClientSeparately() throws Exception {
        for (int i = 0; i < 3; i++) {
            post("/reports", "10.0.0.1");
        }
        assertEquals(429, post("/reports", "10.0.0.1").getStatus());
        assertEquals(200, post("/reports", "10.0.0.2").getStatus());
    }

    @Test
    void allowsAgainOnceTheWindowHasPassed() throws Exception {
        for (int i = 0; i < 3; i++) {
            post("/reports", "10.0.0.1");
        }
        assertEquals(429, post("/reports", "10.0.0.1").getStatus());
        now.addAndGet(Duration.ofMinutes(10).toMillis());
        assertEquals(200, post("/reports", "10.0.0.1").getStatus());
    }

    @Test
    void reportLookupIsLimitedSeparatelyFromSubmissions() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertEquals(200, post("/reports/track/lookup", "10.0.0.1").getStatus());
        }
        MockHttpServletResponse rejected = post("/reports/track/lookup", "10.0.0.1");
        assertEquals(429, rejected.getStatus());
        assertTrue(rejected.getContentAsString().contains("TOO_MANY_LOOKUPS"));
        // Failed lookups do not use up the client's report submissions.
        assertEquals(200, post("/reports", "10.0.0.1").getStatus());
    }

    @Test
    void ignoresOtherEndpoints() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertEquals(200, post("/auth/login", "10.0.0.1").getStatus());
        }
    }

    @Test
    void zeroTurnsTheLimitOff() throws Exception {
        ReportRateLimitFilter unlimited = new ReportRateLimitFilter(0, Duration.ofMinutes(10), now::get);
        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/reports");
            request.setServletPath("/reports");
            MockHttpServletResponse response = new MockHttpServletResponse();
            unlimited.doFilter(request, response, new MockFilterChain());
            assertEquals(200, response.getStatus());
        }
    }
}
