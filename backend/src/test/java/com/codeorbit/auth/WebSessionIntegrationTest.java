package com.codeorbit.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class WebSessionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Test void browserUsesRotatingHttpOnlyCookieAndChecksOrigin() throws Exception {
        String name="w"+UUID.randomUUID().toString().replace("-", "").substring(0,12);
        var fields=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testpass123","confirmPassword","testpass123");
        var registered=mvc.perform(post("/api/auth/web/register").header("Origin","http://localhost:5173").contentType("application/json").content(json.writeValueAsBytes(fields)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.accessToken").exists()).andExpect(jsonPath("$.refreshToken").doesNotExist()).andReturn().getResponse();
        String header=registered.getHeader("Set-Cookie");
        assertThat(header).contains("HttpOnly", "SameSite=Strict", "Path=/api/auth");
        String old=header.substring(header.indexOf('=')+1,header.indexOf(';'));
        mvc.perform(post("/api/auth/web/refresh").header("Origin","https://attacker.example").cookie(new Cookie("codeorbit_refresh",old))).andExpect(status().isForbidden());
        var refreshed=mvc.perform(post("/api/auth/web/refresh").header("Origin","http://localhost:5173").cookie(new Cookie("codeorbit_refresh",old)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").doesNotExist()).andReturn().getResponse();
        String newHeader=refreshed.getHeader("Set-Cookie");
        String rotated=newHeader.substring(newHeader.indexOf('=')+1,newHeader.indexOf(';'));
        assertThat(rotated).isNotEqualTo(old);
        mvc.perform(post("/api/auth/web/logout").header("Origin","http://localhost:5173").cookie(new Cookie("codeorbit_refresh",rotated)))
                .andExpect(status().isNoContent()).andExpect(header().string("Set-Cookie",org.hamcrest.Matchers.containsString("Max-Age=0")));
        mvc.perform(post("/api/auth/web/refresh").header("Origin","http://localhost:5173").cookie(new Cookie("codeorbit_refresh",rotated))).andExpect(status().isUnauthorized());
    }
}
