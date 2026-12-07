package com.codeorbit.security;

import com.codeorbit.common.GlobalExceptionHandler.ErrorBody;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import org.springframework.web.filter.OncePerRequestFilter;

public class RateLimitFilter extends OncePerRequestFilter {
    private final RateLimitStore store;
    private final ObjectMapper json;
    public RateLimitFilter(RateLimitStore store, ObjectMapper json) { this.store = store; this.json = json; }
    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws IOException, ServletException {
        String path = req.getRequestURI(); String method = req.getMethod();
        int limit = 0; long window = 60;
        if (method.equals("POST")) {
            if (path.equals("/api/auth/login") || path.equals("/api/auth/web/login")) limit = 20;
            else if (path.equals("/api/auth/forgot-password")) { limit = 20; window = 3600; }
            else if (path.equals("/api/auth/register") || path.equals("/api/auth/web/register") || path.equals("/api/auth/reset-password") || path.equals("/api/auth/verify-email") || path.equals("/api/auth/resend-verification")) limit = 10;
            else if (path.matches("/api/platforms/[0-9]+/verify") || path.equals("/api/users/me/avatar")) limit = 20;
        } else if (method.equals("GET") && path.equals("/api/users/search")) limit = 60;
        if (limit > 0) {
            // Forwarded headers are deliberately ignored unless a trusted proxy is configured separately.
            String category = path.matches("/api/platforms/[0-9]+/verify") ? "/api/platforms/verify" : path;
            long retry = store.consume("ip:" + req.getRemoteAddr() + ":" + category, limit, window);
            if (retry > 0) {
                res.setStatus(429); res.setHeader("Retry-After", Long.toString(retry)); res.setContentType("application/json");
                json.writeValue(res.getOutputStream(), new ErrorBody(Instant.now(), 429, "Too many requests. Try again later.")); return;
            }
        }
        chain.doFilter(req, res);
    }
}
