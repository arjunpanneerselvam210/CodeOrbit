package com.codeorbit.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="app.rate-limits.enabled=true")
@AutoConfigureMockMvc
class AuthRateLimitIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean AuthService auth;
    @Test void loginLimitsAccountIndependentlyOfEmailCasing() throws Exception {
        when(auth.login(any())).thenThrow(new ResponseStatusException(UNAUTHORIZED, "Incorrect email or password"));
        for (int i=0; i<6; i++) {
            var body = Map.of("email", i % 2 == 0 ? "LIMIT@example.com" : "limit@example.com", "password", "invalid");
            var result = mvc.perform(post("/api/auth/login").contentType("application/json").content(json.writeValueAsBytes(body)));
            if (i < 5) result.andExpect(status().isUnauthorized());
            else result.andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After")).andExpect(jsonPath("$.status").value(429));
        }
    }
    @Test void forgotLimitsTheAccountEvenWhenIpChanges() throws Exception {
        var body = json.writeValueAsBytes(Map.of("email", "forgot-limit@example.com"));
        for (int i=0; i<4; i++) {
            final int address = i;
            var result = mvc.perform(post("/api/auth/forgot-password").with(req -> { req.setRemoteAddr("192.0.2." + address); return req; })
                    .contentType("application/json").content(body));
            if (i < 3) result.andExpect(status().isOk());
            else result.andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        }
        verify(auth, times(3)).forgot("forgot-limit@example.com");
    }
}
