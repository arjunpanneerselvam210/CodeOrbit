package com.codeorbit.github;

import com.codeorbit.auth.JwtUtil;
import com.codeorbit.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"app.github-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "app.github-client-id=client","app.github-client-secret=secret"})
@AutoConfigureMockMvc
class GithubOAuthTest {
    @Autowired GithubAccountService accounts;
    @Autowired UserRepository users;
    @Autowired JwtUtil jwt;
    @Autowired OAuthStateStore states;
    @Autowired MockMvc mvc;
    @Autowired com.codeorbit.auth.AuthService auth;
    @Autowired ObjectMapper json;
    @MockitoBean GithubClient github;
    @Test void repositoryScopeRequiresExplicitPrivateAccess() throws Exception {
        String name="o"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        var data=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testpass123","confirmPassword","testpass123");
        mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(data)));
        var user=users.findByEmail(name+"@example.com").orElseThrow();
        var publicUrl=org.springframework.web.util.UriComponentsBuilder.fromUriString(accounts.connect(user.getId()).get("url")).build().getQueryParams();
        var privateUrl=org.springframework.web.util.UriComponentsBuilder.fromUriString(accounts.connect(user.getId(),true).get("url")).build().getQueryParams();
        assertThat(publicUrl.getFirst("scope")).isEqualTo("public_repo");
        assertThat(privateUrl.getFirst("scope")).isEqualTo("repo");
    }
    @Test void callbackFailuresReturnToTheApp() throws Exception {
        mvc.perform(get("/api/github/callback").param("error", "access_denied"))
            .andExpect(status().isFound()).andExpect(redirectedUrl("http://localhost:5173/github?error=authorization"));
        mvc.perform(get("/api/github/callback").param("code", "code").param("state", "invalid"))
            .andExpect(status().isFound()).andExpect(redirectedUrl("http://localhost:5173/github?error=connection"));
    }
    @Test void passwordChangeInvalidatesPendingAuthorization() throws Exception {
        String name="o"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        var data=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testpass123","confirmPassword","testpass123");
        mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(data)));
        var user=users.findByEmail(name+"@example.com").orElseThrow();
        String state=org.springframework.web.util.UriComponentsBuilder.fromUriString(accounts.connect(user.getId()).get("url")).build().getQueryParams().getFirst("state");
        auth.changePassword(user.getId(),new com.codeorbit.auth.Requests.ChangePassword("testpass123","replacement123"));
        assertThatThrownBy(()->accounts.callback("code",state)).isInstanceOf(ResponseStatusException.class);
    }
    @Test void stateIsBoundToUserExpiresAndCannotBeReplayed() throws Exception {
        String name="o"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        var data=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testpass123","confirmPassword","testpass123");
        mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(data)));
        var user=users.findByEmail(name+"@example.com").orElseThrow();
        String state=org.springframework.web.util.UriComponentsBuilder.fromUriString(accounts.connect(user.getId()).get("url")).build().getQueryParams().getFirst("state");
        assertThat(state).matches("[A-Za-z0-9_-]{43}").doesNotContain(".");
        assertThat(states.findAll()).anyMatch(row -> row.getStateHash().equals(JwtUtil.hash(state)));
        assertThatThrownBy(()->accounts.callback("code",state+"x")).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->accounts.callback("code",jwt.issue(user,"github-oauth",Duration.ofSeconds(-1)))).isInstanceOf(ResponseStatusException.class);
        String expired=org.springframework.web.util.UriComponentsBuilder.fromUriString(accounts.connect(user.getId()).get("url")).build().getQueryParams().getFirst("state");
        var expiredRow=states.findAll().stream().filter(row -> row.getStateHash().equals(JwtUtil.hash(expired))).findFirst().orElseThrow();
        expiredRow.setExpiresAt(java.time.Instant.now().minusSeconds(1)); states.saveAndFlush(expiredRow);
        assertThatThrownBy(()->accounts.callback("code",expired)).isInstanceOf(ResponseStatusException.class);
        when(github.exchangeCode(anyString(),anyString(),anyString(),anyString())).thenReturn(json.createObjectNode().put("access_token","private"));
        when(github.get(eq("private"),eq("/user"))).thenReturn(json.createObjectNode().put("login","coder"));
        when(github.get(eq("private"),eq("/repos/coder/CodeOrbit"))).thenReturn(json.readTree("""
                {"name":"CodeOrbit","owner":{"login":"coder"},"default_branch":"main","html_url":"https://github.com/coder/CodeOrbit","permissions":{"push":true}}
                """));
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),isNull())).thenReturn(json.createObjectNode());
        accounts.callback("code",state);
        assertThat(accounts.status(user.getId())).containsEntry("connected",true);
        assertThatThrownBy(()->accounts.callback("code",state)).isInstanceOf(ResponseStatusException.class);
        when(github.get(eq("private"),eq("/repos/coder/Chosen"))).thenReturn(json.readTree("""
                {"name":"Chosen","owner":{"login":"coder"},"default_branch":"main","html_url":"https://github.com/coder/Chosen","permissions":{"push":true}}
                """));
        accounts.select(user.getId(), "coder", "Chosen", false, true);
        doThrow(new org.springframework.web.client.ResourceAccessException("offline")).doNothing()
                .when(github).revokeGrant("client", "secret", "private");
        assertThatThrownBy(() -> accounts.disconnect(user.getId())).isInstanceOf(ResponseStatusException.class);
        assertThat(accounts.status(user.getId())).containsEntry("connected",true);
        accounts.disconnect(user.getId());
        verify(github, times(2)).revokeGrant("client", "secret", "private");
        assertThat(accounts.status(user.getId())).containsEntry("connected",false);
        String next=org.springframework.web.util.UriComponentsBuilder.fromUriString(accounts.connect(user.getId()).get("url")).build().getQueryParams().getFirst("state");
        accounts.callback("code",next);
        assertThat((GithubAccountService.RepoView)accounts.status(user.getId()).get("repository"))
                .extracting(GithubAccountService.RepoView::name).isEqualTo("Chosen");
    }
}
