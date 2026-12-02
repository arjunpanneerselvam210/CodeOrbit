package com.codeorbit;

import com.codeorbit.auth.*;
import com.codeorbit.user.*;
import com.fasterxml.jackson.databind.*;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.*;
import org.springframework.test.web.servlet.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class FoundationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired ResetRepository resets;
    private static final String PASSWORD = "valid-pass123";
    private ResultActions send(String path, Object data) throws Exception {
        return mvc.perform(post("/api/auth/"+path).contentType("application/json").content(json.writeValueAsBytes(data)));
    }
    private String register(String name) throws Exception {
        var fields = Map.of("username",name,"fullName","Account "+name,"email",name+"@example.com",
                "password",PASSWORD,"confirmPassword",PASSWORD);
        var response = send("register",fields).andExpect(status().isCreated()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).get("accessToken").asText();
    }
    @Test void loginRefreshAndReadOwnProfile() throws Exception {
        register("reader");
        var login = send("login",Map.of("email","reader@example.com","password",PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse();
        var session = json.readTree(login.getContentAsByteArray());
        send("refresh",Map.of("refreshToken",session.get("refreshToken").asText())).andExpect(status().isOk());
        send("refresh",Map.of("refreshToken",session.get("accessToken").asText())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization","Bearer "+session.get("accessToken").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("reader"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }
    @Test void duplicateEmailRejected() throws Exception {
        register("existing");
        send("register",Map.of("username","newuser","fullName","Another","email","EXISTING@example.com",
                "password",PASSWORD,"confirmPassword",PASSWORD)).andExpect(status().isConflict());
    }
    @Test void wrongPasswordRejected() throws Exception {
        register("wrongpass");
        send("login",Map.of("email","wrongpass@example.com","password","incorrect")).andExpect(status().isUnauthorized());
    }
    @Test void privateEndpointRequiresAccessToken() throws Exception {
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
    }
    @Test void otherUserCannotReadProfileById() throws Exception {
        String token = register("firstuser");
        register("seconduser");
        var id = users.findByEmail("seconduser@example.com").orElseThrow().getId();
        mvc.perform(get("/api/users/"+id).header("Authorization","Bearer "+token)).andExpect(status().isNotFound());
        mvc.perform(get("/api/users/me").param("id",id.toString()).header("Authorization","Bearer "+token))
                .andExpect(jsonPath("$.username").value("firstuser"));
    }
    @Test void resetTokenExpiresAndCanBeUsedOnlyOnce(CapturedOutput output) throws Exception {
        String access = register("recovery");
        String email = "recovery@example.com";
        String response = send("forgot-password",Map.of("email",email)).andReturn().getResponse().getContentAsString();
        send("forgot-password",Map.of("email","unknown@example.com")).andExpect(content().string(response));
        String raw = lastToken(output);
        var row = resets.findAll().stream().filter(t -> t.getTokenHash().equals(JwtUtil.hash(raw))).findFirst().orElseThrow();
        row.setExpiresAt(Instant.now().minusSeconds(1));
        resets.save(row);
        send("reset-password",Map.of("token",raw,"newPassword","replacement1")).andExpect(status().isBadRequest());
        send("forgot-password",Map.of("email",email));
        var payload = Map.of("token",lastToken(output),"newPassword","replacement1");
        send("reset-password",payload).andExpect(status().isNoContent());
        send("reset-password",payload).andExpect(status().isBadRequest());
        send("login",Map.of("email",email,"password","replacement1")).andExpect(status().isOk());
        mvc.perform(get("/api/users/me").header("Authorization","Bearer "+access)).andExpect(status().isUnauthorized());
    }
    private String lastToken(CapturedOutput output) {
        var tokens = Pattern.compile("/reset-password\\?token=([A-Za-z0-9_-]+)").matcher(output.getOut());
        String last = null;
        while (tokens.find()) last = tokens.group(1);
        assertThat(last).isNotNull();
        return last;
    }
}
