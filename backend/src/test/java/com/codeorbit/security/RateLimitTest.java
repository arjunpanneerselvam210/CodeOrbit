package com.codeorbit.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import static org.assertj.core.api.Assertions.*;

class RateLimitTest {
    @Test void limitsPerKeyAndExpires() {
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        var store = new InMemoryRateLimitStore(clock);
        assertThat(store.consume("a", 2, 60)).isZero();
        assertThat(store.consume("a", 2, 60)).isZero();
        assertThat(store.consume("a", 2, 60)).isEqualTo(60);
        assertThat(store.consume("b", 2, 60)).isZero();
    }
    @Test void limitsLoginByIpAndReturnsExistingErrorShape() throws Exception {
        var filter = new RateLimitFilter(new InMemoryRateLimitStore(), new ObjectMapper().registerModule(new JavaTimeModule()));
        for (int i = 0; i < 21; i++) {
            var req = new MockHttpServletRequest("POST", "/api/auth/login");
            var response = new MockHttpServletResponse();
            filter.doFilter(req, response, new MockFilterChain());
            if (i == 20) {
                assertThat(response.getStatus()).isEqualTo(429);
                assertThat(response.getHeader("Retry-After")).isNotBlank();
                assertThat(response.getContentAsString()).contains("\"status\":429", "Too many requests");
            } else assertThat(response.getStatus()).isEqualTo(200);
        }
    }
    @Test void limitsOtherProtectedRoutes() throws Exception {
        ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());
        for (String[] route : new String[][] {{"POST", "/api/auth/register", "10"}, {"POST", "/api/auth/forgot-password", "20"},
                {"POST", "/api/auth/reset-password", "10"}, {"POST", "/api/platforms/17/verify", "20"},
                {"POST", "/api/users/me/avatar", "20"}, {"GET", "/api/users/search", "60"}}) {
            var filter = new RateLimitFilter(new InMemoryRateLimitStore(), json);
            int max = Integer.parseInt(route[2]);
            for (int i = 0; i <= max; i++) {
                var response = new MockHttpServletResponse();
                filter.doFilter(new MockHttpServletRequest(route[0], route[1]), response, new MockFilterChain());
                assertThat(response.getStatus()).as(route[1]).isEqualTo(i == max ? 429 : 200);
            }
        }
    }
}
