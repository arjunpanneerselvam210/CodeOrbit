package dev.codeorbit;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.*;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
class SecurityConfiguration {
  record Identity(UUID owner, UUID session) {}

  static String cookie(HttpServletRequest req, String name) {
    if (req.getCookies() != null)
      for (var c : req.getCookies()) if (name.equals(c.getName())) return c.getValue();
    return "";
  }

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, JdbcClient db, SessionTokens tokens)
      throws Exception {
    return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .requestCache(c -> c.disable())
        .logout(c -> c.disable())
        // A required custom header prevents simple cross-origin form submissions. No CORS grants
        // are issued.
        .csrf(c -> c.disable())
        .addFilterBefore(
            new OncePerRequestFilter() {
              protected void doFilterInternal(
                  HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                  throws IOException, ServletException {
                if (!Set.of("GET", "HEAD").contains(req.getMethod())
                    && !"1".equals(req.getHeader("X-CodeOrbit-Request"))) {
                  res.setStatus(403);
                  return;
                }
                var identity =
                    tokens
                        .verify(cookie(req, "__Host-access"))
                        .flatMap(
                            id ->
                                db.sql(
                                        "select owner, id from web_session where id=? and"
                                            + " expires>now()")
                                    .param(id)
                                    .query((r, i) -> new Identity(r.getObject(1, UUID.class), id))
                                    .optional());
                identity.ifPresent(
                    user ->
                        SecurityContextHolder.getContext()
                            .setAuthentication(
                                new UsernamePasswordAuthenticationToken(
                                    user, null, List.of(new SimpleGrantedAuthority("WEB")))));
                chain.doFilter(req, res);
              }
            },
            AnonymousAuthenticationFilter.class)
        .authorizeHttpRequests(
            r ->
                r.dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/platforms",
                        "/api/health",
                        "/api/extension/status",
                        "/api/extension/overview",
                        "/api/extension/archive/options")
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.POST,
                        "/api/auth/register",
                        "/api/auth/login",
                        "/api/auth/refresh",
                        "/api/auth/logout",
                        "/api/extension/pair",
                        "/api/extension/exchange",
                        "/api/extension/observations",
                        "/api/extension/archive/preview",
                        "/api/extension/archive/save")
                    .permitAll()
                    .requestMatchers("/api/account/**")
                    .hasAuthority("WEB")
                    .anyRequest()
                    .denyAll())
        .build();
  }
}
