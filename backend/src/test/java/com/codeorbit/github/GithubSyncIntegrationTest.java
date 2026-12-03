package com.codeorbit.github;

import com.codeorbit.user.UserRepository;
import com.fasterxml.jackson.databind.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties="app.github-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@AutoConfigureMockMvc
class GithubSyncIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired GithubStore accounts;
    @Autowired RepositoryStore repos;
    @Autowired SyncStore records;
    @Autowired GithubSyncService sync;
    @MockitoBean GithubClient github;
    String token;
    long userId;
    final String secret="AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

    @BeforeEach void setup() throws Exception {
        String name="g"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        var fields=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testpass123","confirmPassword","testpass123");
        var result=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andReturn();
        var session=json.readTree(result.getResponse().getContentAsByteArray());
        token=session.path("accessToken").asText(); userId=session.path("user").path("id").asLong();
        var a=new GithubAccount();a.setUser(users.findById(userId).orElseThrow());a.setGithubUsername("coder");
        a.setEncryptedAccessToken(new EncryptionUtil(secret).encrypt("token"));a.setConnectedAt(Instant.now());a.setAutoSync(false);
        accounts.saveAndFlush(a);
        var r=new GithubRepository();r.setGithubAccount(a);r.setOwnerLogin("coder");r.setRepositoryName("CodeOrbit");
        r.setRepositoryUrl("https://github.com/coder/CodeOrbit");r.setDefaultBranch("main");r.setSelected(true);repos.saveAndFlush(r);
    }
    long submission(String id,String code) throws Exception {
        Map<String,Object> body=new HashMap<>();
        body.put("platform","LEETCODE");body.put("platformProblemId","1");body.put("title","Two Sum");
        body.put("problemUrl","https://leetcode.com/problems/two-sum/");body.put("language","Java");
        body.put("status","ACCEPTED");body.put("sourceCode",code);body.put("externalSubmissionId",id);
        var result=mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token)
                .contentType("application/json").content(json.writeValueAsBytes(body))).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return json.readTree(result.getResponse().getContentAsByteArray()).at("/submission/id").asLong();
    }
    JsonNode file(String code,String sha) {
        var node=json.createObjectNode();node.put("content",Base64.getEncoder().encodeToString(code.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        node.put("sha",sha);return node;
    }
    JsonNode commit() { return json.createObjectNode().set("commit",json.createObjectNode().put("sha","abc").put("html_url","https://github.com/coder/CodeOrbit/commit/abc")); }
    @Test void otherUserCannotSyncSubmission() throws Exception {
        long id=submission("private","private code");
        String name="other"+UUID.randomUUID().toString().replace("-","").substring(0,8);
        var fields=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testpass123","confirmPassword","testpass123");
        var response=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andReturn();
        String other=json.readTree(response.getResponse().getContentAsByteArray()).path("accessToken").asText();
        var result=mvc.perform(post("/api/github/sync/"+id).header("Authorization","Bearer "+other)).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(404);
    }
    @Test void skipConflictAndReadmePreservesExistingText() throws Exception {
        long id=submission("skip","new code");
        when(github.contents(anyString(),anyString(),anyString(),endsWith("Two Sum.java"),anyString())).thenReturn(file("old","sha"));
        assertThat(sync.sync(userId,id,GithubSyncService.Action.SKIP,false).status()).isEqualTo("SKIPPED");
        assertThat(sync.sync(userId,id,null,false).status()).isEqualTo("SKIPPED");
        verify(github,never()).putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class));
    }
    @Test void duplicateSubmissionCanResolveConflictWithoutCreatingAnotherEvent() throws Exception {
        var account=accounts.findByUserId(userId).orElseThrow();account.setAutoSync(true);accounts.save(account);
        when(github.contents(anyString(),anyString(),anyString(),endsWith("Two Sum.java"),anyString())).thenReturn(file("old","sha"));
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class))).thenReturn(commit());
        long id=submission("resolve","new");
        assertThat(records.findBySubmissionId(id).orElseThrow().getSyncStatus()).isEqualTo(GithubSyncRecord.Status.CONFLICT);
        Map<String,Object> body=new HashMap<>();
        body.put("platform","LEETCODE");body.put("platformProblemId","1");body.put("title","Two Sum");
        body.put("problemUrl","https://leetcode.com/problems/two-sum/");body.put("language","Java");
        body.put("status","ACCEPTED");body.put("sourceCode","new");body.put("externalSubmissionId","resolve");
        body.put("conflictAction","KEEP_BOTH");
        var result=mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token)
                .contentType("application/json").content(json.writeValueAsBytes(body))).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(result.getResponse().getContentAsByteArray()).at("/sync/status").asText()).isEqualTo("SYNCED");
    }
    @Test void createsFileAndReadmeThenSkipsSameCode() throws Exception {
        long id=submission("one","class A {}");
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class))).thenReturn(commit());
        var result=sync.sync(userId,id,null,false);
        assertThat(result.status()).isEqualTo("SYNCED");
        assertThat(result.filePath()).isEqualTo("Leetcode/1. Two Sum/Two Sum.java");
        assertThat(sync.sync(userId,id,null,false).status()).isEqualTo("SYNCED");
        verify(github,times(2)).putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class));
        long second=submission("two","class A {}  ");
        when(github.contents(anyString(),anyString(),anyString(),endsWith("Two Sum.java"),anyString())).thenReturn(file("class A {}","sha"));
        assertThat(sync.sync(userId,second,null,false).status()).isEqualTo("SKIPPED");
    }
    @Test void conflictKeepBothAndReplace() throws Exception {
        when(github.contents(anyString(),anyString(),anyString(),endsWith("Two Sum.java"),anyString())).thenReturn(file("old","old-sha"));
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class))).thenReturn(commit());
        long first=submission("conflict","new");
        assertThat(sync.sync(userId,first,null,false).code()).isEqualTo("SAME_LANGUAGE_EXISTS");
        assertThat(sync.sync(userId,first,GithubSyncService.Action.KEEP_BOTH,false).filePath()).endsWith("Two Sum (2).java");
        long second=submission("replace","replacement");
        assertThat(sync.sync(userId,second,GithubSyncService.Action.REPLACE,false).status()).isEqualTo("SYNCED");
        verify(github).putContents(anyString(),anyString(),anyString(),endsWith("Two Sum.java"),anyString(),anyString(),eq("replacement"),eq("old-sha"));
    }
    @Test void failedReadmeRetryDoesNotWriteSolutionTwice() throws Exception {
        long id=submission("retry","class Retry {}");
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class)))
                .thenReturn(commit()).thenThrow(new ResourceAccessException("offline")).thenReturn(commit());
        assertThat(sync.sync(userId,id,null,false).status()).isEqualTo("FAILED");
        long record=records.findBySubmissionId(id).orElseThrow().getId();
        assertThat(sync.retry(userId,record).status()).isEqualTo("SYNCED");
        verify(github,times(1)).putContents(anyString(),anyString(),anyString(),endsWith("Two Sum.java"),anyString(),anyString(),anyString(),nullable(String.class));
        assertThat(records.findBySubmissionId(id).orElseThrow().getRetryCount()).isOne();
    }
}
