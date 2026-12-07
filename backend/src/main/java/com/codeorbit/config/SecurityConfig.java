package com.codeorbit.config;

import com.codeorbit.auth.TokenService;
import com.codeorbit.common.GlobalExceptionHandler.ErrorBody;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;

@Configuration
public class SecurityConfig {
    @Bean BCryptPasswordEncoder encoder() { return new BCryptPasswordEncoder(); }

    @Bean SecurityFilterChain security(HttpSecurity http, TokenService tokens, ObjectMapper json, com.codeorbit.security.RateLimitStore rateLimits,
                                       @Value("${app.rate-limits.enabled:true}") boolean rateLimitEnabled) throws Exception {
        return http.csrf(csrf -> csrf.disable()).cors(cors -> {})
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.requestMatchers("/api/users/me/**").authenticated().requestMatchers("/api/auth/**", "/api/users/*/profile", "/api/users/*/avatar", "/api/users/*/heatmap", "/api/users/*/learning-progress", "/api/users/*/followers", "/api/users/*/following", "/api/github/callback").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> {
                    res.setStatus(401);
                    res.setContentType("application/json");
                    json.writeValue(res.getOutputStream(), new ErrorBody(Instant.now(), 401, "Please sign in"));
                }))
                .addFilterBefore(new com.codeorbit.security.RateLimitFilter(rateLimitEnabled ? rateLimits : (key, count, seconds) -> 0, json), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new JwtFilter(tokens), UsernamePasswordAuthenticationFilter.class).build();
    }

    @Bean CorsConfigurationSource corsConfigurationSource(@Value("${app.frontend-url}") String origin,
            @Value("${app.extension-origin:}") String extensionOrigin,
            @Value("${app.additional-frontend-origin:}") String additionalOrigin) {
        CorsConfiguration config = new CorsConfiguration();
        var origins = new java.util.ArrayList<String>();
        origins.add(origin);
        if (!extensionOrigin.isBlank()) origins.add(extensionOrigin);
        if (!additionalOrigin.isBlank() && !origins.contains(additionalOrigin)) origins.add(additionalOrigin);
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET","POST","PUT","DELETE","OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization","Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
