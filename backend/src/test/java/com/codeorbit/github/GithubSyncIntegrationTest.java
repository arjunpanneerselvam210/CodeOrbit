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
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired GithubSyncService sync;
    @MockitoBean GithubClient github;
    @MockitoBean LeetCodeProblemDetails problemDetails;
    @MockitoBean PlatformProblemStatements platformStatements;
    String token;
    long userId;
    final String secret="AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

    @BeforeEach void setup() throws Exception {
        String name="g"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        var fields=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testpass123","confirmPassword","testpass123");
        var result=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andReturn();
        var session=json.readTree(result.getResponse().getContentAsByteArray());
        token=session.path("accessToken").asText(); userId=session.path("user").path("id").asLong();
        com.codeorbit.TestPlatforms.connectAll(jdbc,userId);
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
        body.put("status","ACCEPTED");body.put("sourceCode",code);body.put("externalSubmissionId",id);body.put("submittedAt","2026-09-09T14:39:30Z");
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
        when(github.contents(anyString(),anyString(),anyString(),endsWith("0001-two-sum-09-09-2026-14-39-30.java"),anyString())).thenReturn(file("old","sha"));
        assertThat(sync.sync(userId,id,GithubSyncService.Action.SKIP,false).status()).isEqualTo("SKIPPED");
        assertThat(sync.sync(userId,id,null,false).status()).isEqualTo("SKIPPED");
        verify(github,never()).putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class));
    }
    @Test void duplicateSubmissionCanResolveConflictWithoutCreatingAnotherEvent() throws Exception {
        var account=accounts.findByUserId(userId).orElseThrow();account.setAutoSync(true);accounts.save(account);
        when(github.contents(anyString(),anyString(),anyString(),endsWith("0001-two-sum-09-09-2026-14-39-30.java"),anyString())).thenReturn(file("old","sha"));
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
        assertThat(result.filePath()).isEqualTo("Leetcode/0001-two-sum/0001-two-sum-09-09-2026-14-39-30.java");
        assertThat(sync.sync(userId,id,null,false).status()).isEqualTo("SYNCED");
        verify(github,times(2)).putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class));
        long second=submission("two","class A {}  ");
        when(github.contents(anyString(),anyString(),anyString(),endsWith("0001-two-sum-09-09-2026-14-39-30.java"),anyString())).thenReturn(file("class A {}","sha"));
        assertThat(sync.sync(userId,second,null,false).status()).isEqualTo("SKIPPED");
    }
    @Test void newReadmeIncludesFetchedProblemAndNumberedFolder() throws Exception {
        when(problemDetails.fetch(any())).thenReturn(Optional.of(new LeetCodeProblemDetails.Details("1","Easy","<p>Find two numbers.</p>",List.of("Arrays", "Hashing"))));
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class))).thenReturn(commit());
        long id=submission("with-question","class A {}");
        var result=sync.sync(userId,id,null,false);
        assertThat(result.status()).isEqualTo("SYNCED");
        assertThat(result.filePath()).startsWith("Leetcode/0001-two-sum/");
        var filtered=mvc.perform(get("/api/submissions").param("topic","Arrays").param("difficulty","EASY")
                .header("Authorization","Bearer "+token)).andReturn();
        assertThat(json.readTree(filtered.getResponse().getContentAsByteArray()).path("totalItems").asInt()).isEqualTo(1);
        verify(github).putContents(anyString(),anyString(),anyString(),endsWith("/README.md"),anyString(),anyString(),argThat(body ->
                body.startsWith("# [1. Two Sum](https://leetcode.com/problems/two-sum/)\n\n## Easy\n\n---")
                && body.contains("<p>Find two numbers.</p>") && !body.contains("No notes provided.")),nullable(String.class));
    }
    @Test void refreshesOnlyTrackedLeetcodeMetadata() throws Exception {
        var unique="refresh-"+UUID.randomUUID();
        var data=Map.of("platform","LEETCODE","platformProblemId",unique,"title","Refresh example",
                "problemUrl","https://leetcode.com/problems/"+unique+"/","language","Java","status","ACCEPTED",
                "sourceCode","class A {}","externalSubmissionId",unique);
        var created=mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token)
                .contentType("application/json").content(json.writeValueAsBytes(data))).andReturn();
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        when(problemDetails.fetch(any())).thenReturn(Optional.of(new LeetCodeProblemDetails.Details("1","Easy","<p>Question</p>",List.of("Graphs"))));
        String name="other"+UUID.randomUUID().toString().replace("-","").substring(0,8);
        var fields=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testpass123","confirmPassword","testpass123");
        var register=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andReturn();
        String other=json.readTree(register.getResponse().getContentAsByteArray()).path("accessToken").asText();
        var empty=mvc.perform(post("/api/analytics/refresh-leetcode-metadata").header("Authorization","Bearer "+other)).andReturn();
        assertThat(json.readTree(empty.getResponse().getContentAsByteArray()).path("attempted").asInt()).isZero();
        verify(problemDetails,never()).fetch(any());
        var refreshed=mvc.perform(post("/api/analytics/refresh-leetcode-metadata").header("Authorization","Bearer "+token)).andReturn();
        assertThat(refreshed.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(refreshed.getResponse().getContentAsByteArray()).path("updated").asInt()).isEqualTo(1);
        var filtered=mvc.perform(get("/api/submissions").param("topic","Graphs").header("Authorization","Bearer "+token)).andReturn();
        assertThat(json.readTree(filtered.getResponse().getContentAsByteArray()).path("totalItems").asInt()).isEqualTo(1);
    }
    @Test void laterSyncRecoversUnavailableQuestionWithoutLosingNotes() throws Exception {
        Map<String,Object> body=new HashMap<>();
        body.put("platform","CODEFORCES"); body.put("platformProblemId","4A"); body.put("title","Watermelon");
        body.put("problemUrl","https://codeforces.com/problemset/problem/4/A"); body.put("language","Java");
        body.put("status","ACCEPTED"); body.put("sourceCode","class A {} "); body.put("externalSubmissionId","cf-recover");
        body.put("submittedAt","2026-09-09T14:39:30Z");
        var created=mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token)
                .contentType("application/json").content(json.writeValueAsBytes(body))).andReturn();
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        long id=json.readTree(created.getResponse().getContentAsByteArray()).at("/submission/id").asLong();
        String old="# [Watermelon](https://codeforces.com/problemset/problem/4/A)\n\n## Not available\n\n---\n\nProblem statement unavailable. Follow the problem link above.\n\n<!-- codeorbit-submission-999 -->\n\nSaved notes";
        when(github.contents(anyString(),anyString(),anyString(),endsWith("/README.md"),anyString())).thenReturn(file(old,"readme-sha"));
        when(platformStatements.fetch(any())).thenReturn(Optional.of(new PlatformProblemStatements.Details("Recovered question",null)));
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class))).thenReturn(commit());
        assertThat(sync.sync(userId,id,null,false).status()).isEqualTo("SYNCED");
        verify(github).putContents(anyString(),anyString(),anyString(),endsWith("/README.md"),anyString(),anyString(),argThat(value ->
                value.contains("Recovered question") && value.contains("Saved notes") && !value.contains("Problem statement unavailable.")),eq("readme-sha"));
    }
    @Test void savesSupportedDifficultyFromHackerRankQuestion() throws Exception {
        var unique="challenge-"+UUID.randomUUID();
        var body=Map.of("platform","HACKERRANK","platformProblemId",unique,"title","A challenge",
                "problemUrl","https://www.hackerrank.com/challenges/"+unique+"/problem","language","Java",
                "status","ACCEPTED","sourceCode","class A {}","externalSubmissionId",unique);
        var created=mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token)
                .contentType("application/json").content(json.writeValueAsBytes(body))).andReturn();
        long id=json.readTree(created.getResponse().getContentAsByteArray()).at("/submission/id").asLong();
        when(platformStatements.fetch(any())).thenReturn(Optional.of(new PlatformProblemStatements.Details("Question", "Medium")));
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class))).thenReturn(commit());
        assertThat(sync.sync(userId,id,null,false).status()).isEqualTo("SYNCED");
        var filtered=mvc.perform(get("/api/submissions").param("difficulty","MEDIUM").header("Authorization","Bearer "+token)).andReturn();
        assertThat(json.readTree(filtered.getResponse().getContentAsByteArray()).path("totalItems").asInt()).isEqualTo(1);
    }
    @Test void refreshesKnownPlatformDifficultiesWithoutConvertingBasic() throws Exception {
        for (String platform:List.of("HACKERRANK", "GFG")) {
            var id=platform.toLowerCase()+"-"+UUID.randomUUID();
            var url=platform.equals("GFG")?"https://www.geeksforgeeks.org/problems/"+id+"/1":"https://www.hackerrank.com/challenges/"+id+"/problem";
            var body=Map.of("platform",platform,"platformProblemId",id,"title",id,"problemUrl",url,"language","Java","status","ACCEPTED","sourceCode","code","externalSubmissionId",id);
            var created=mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(body))).andReturn();
            assertThat(created.getResponse().getStatus()).isEqualTo(201);
        }
        when(platformStatements.fetch(any())).thenAnswer(invocation -> {
            com.codeorbit.problem.Problem p=invocation.getArgument(0);
            return Optional.of(new PlatformProblemStatements.Details("Question",p.getPlatform()==com.codeorbit.platform.Platform.GFG?"Basic":"Medium"));
        });
        String name="other"+UUID.randomUUID().toString().replace("-","").substring(0,8);
        var fields=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testpass123","confirmPassword","testpass123");
        var register=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andReturn();
        String other=json.readTree(register.getResponse().getContentAsByteArray()).path("accessToken").asText();
        var empty=mvc.perform(post("/api/analytics/refresh-platform-difficulty").header("Authorization","Bearer "+other)).andReturn();
        assertThat(json.readTree(empty.getResponse().getContentAsByteArray()).path("attempted").asInt()).isZero();
        verify(platformStatements,never()).fetch(any());
        var response=mvc.perform(post("/api/analytics/refresh-platform-difficulty").header("Authorization","Bearer "+token)).andReturn();
        assertThat(response.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(response.getResponse().getContentAsByteArray()).path("updated").asInt()).isEqualTo(1);
        var filtered=mvc.perform(get("/api/submissions").param("difficulty","MEDIUM").header("Authorization","Bearer "+token)).andReturn();
        assertThat(json.readTree(filtered.getResponse().getContentAsByteArray()).path("totalItems").asInt()).isEqualTo(1);
    }

    @Test void conflictKeepBothAndReplace() throws Exception {
        when(github.contents(anyString(),anyString(),anyString(),endsWith("0001-two-sum-09-09-2026-14-39-30.java"),anyString())).thenReturn(file("old","old-sha"));
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class))).thenReturn(commit());
        long first=submission("conflict","new");
        assertThat(sync.sync(userId,first,null,false).code()).isEqualTo("SAME_LANGUAGE_EXISTS");
        assertThat(sync.sync(userId,first,GithubSyncService.Action.KEEP_BOTH,false).filePath()).endsWith("0001-two-sum-09-09-2026-14-39-30 (2).java");
        long second=submission("replace","replacement");
        assertThat(sync.sync(userId,second,GithubSyncService.Action.REPLACE,false).status()).isEqualTo("SYNCED");
        verify(github).putContents(anyString(),anyString(),anyString(),endsWith("0001-two-sum-09-09-2026-14-39-30.java"),anyString(),anyString(),eq("replacement"),eq("old-sha"));
    }
    @Test void failedReadmeRetryDoesNotWriteSolutionTwice() throws Exception {
        long id=submission("retry","class Retry {}");
        when(github.putContents(anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),anyString(),nullable(String.class)))
                .thenReturn(commit()).thenThrow(new ResourceAccessException("offline")).thenReturn(commit());
        assertThat(sync.sync(userId,id,null,false).status()).isEqualTo("FAILED");
        long record=records.findBySubmissionId(id).orElseThrow().getId();
        assertThat(sync.retry(userId,record).status()).isEqualTo("SYNCED");
        verify(github,times(1)).putContents(anyString(),anyString(),anyString(),endsWith("0001-two-sum-09-09-2026-14-39-30.java"),anyString(),anyString(),anyString(),nullable(String.class));
        assertThat(records.findBySubmissionId(id).orElseThrow().getRetryCount()).isOne();
    }
}
