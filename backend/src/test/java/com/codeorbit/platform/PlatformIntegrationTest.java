package com.codeorbit.platform;

import com.fasterxml.jackson.databind.*;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.client.RestTemplate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PlatformIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired RestTemplate http;
    @Autowired PlatformRepository accounts;
    MockRestServiceServer upstream;
    String owner;
    static final String PATH = "/api/platforms";
    static final String INFO = "https://codeforces.com/api/user.info?handles=sample";
    static final String STATUS = "https://codeforces.com/api/user.status?handle=sample";
    static final String HISTORY = STATUS + "&from=1&count=10001";
    static final String LEET = "https://leetcode.com/graphql";
    static final String GFG = "https://authapi.geeksforgeeks.org/api-get/user-profile-info/?handle=sample&article_count=false&redirect=true";

    @BeforeEach void setup() throws Exception {
        upstream = MockRestServiceServer.bindTo(http).build();
        owner = user();
    }
    @AfterEach void verifyRequests() { upstream.verify(); }

    String user() throws Exception {
        String name = "p"+UUID.randomUUID().toString().substring(0,8);
        var fields = Map.of("username",name,"fullName",name,"email",name+"@example.com",
                "password","test-password","confirmPassword","test-password");
        var result = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(fields))).andExpect(status().isCreated());
        return body(result).path("accessToken").asText();
    }
    JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }
    ResultActions send(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mvc.perform(request.header("Authorization","Bearer "+token));
    }
    ResultActions connect(String platform) throws Exception {
        return send(post(PATH+"/connect").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("platform",platform,"username","sample"))),owner);
    }
    void reply(String url, String payload) {
        upstream.expect(requestTo(url)).andRespond(withSuccess(payload,MediaType.APPLICATION_JSON));
    }
    void profile(String organization) {
        reply(INFO,"{\"status\":\"OK\",\"result\":[{\"handle\":\"sample\",\"organization\":\""+organization+"\"}]}");
    }
    void history() {
        upstream.expect(requestTo(STATUS)).andRespond(withSuccess(new ClassPathResource("platform/codeforces-status.json"),MediaType.APPLICATION_JSON));
    }
    void allowSync(long id) {
        var row = accounts.findById(id).orElseThrow();
        row.setLastSyncAttemptAt(Instant.now().minusSeconds(901));
        accounts.save(row);
    }

    @Test void codeforcesConnectVerifySyncAndCooldown() throws Exception {
        profile("");history();
        var account = body(connect("CODEFORCES").andExpect(status().isCreated())
                .andExpect(jsonPath("$.importedTotal").value(2)).andExpect(jsonPath("$.importedAttempted").value(3)));
        long id = account.get("id").asLong();
        String base = PATH+"/"+id;
        upstream.reset();
        profile(account.get("verificationCode").asText());
        send(post(base+"/verify"),owner).andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));
        send(post(base+"/sync"),owner).andExpect(status().isTooManyRequests());
        allowSync(id);
        upstream.reset();
        profile("");history();
        send(post(base+"/sync"),owner).andExpect(status().isOk()).andExpect(jsonPath("$.connectionStatus").value("CONNECTED"));
    }

    @Test void failedSyncKeepsLastSuccessfulCountsAndPersistsError() throws Exception {
        profile("");history();
        var account = body(connect("CODEFORCES"));
        long id = account.get("id").asLong();
        allowSync(id);
        upstream.reset();
        upstream.expect(requestTo(INFO)).andRespond(withServerError());
        send(post(PATH+"/"+id+"/sync"),owner).andExpect(jsonPath("$.connectionStatus").value("ERROR"));
        var stored = body(send(get(PATH),owner)).get(0);
        assertThat(stored.get("lastError").asText()).contains("unavailable");
        assertThat(stored.get("importedTotal").asInt()).isEqualTo(2);
        assertThat(Instant.parse(stored.get("lastSyncedAt").asText())).isCloseTo(
                Instant.parse(account.get("lastSyncedAt").asText()),org.assertj.core.api.Assertions.within(1,java.time.temporal.ChronoUnit.MILLIS));
        send(post(PATH+"/"+id+"/sync"),owner).andExpect(status().isTooManyRequests());
    }

    @Test void importsRecentCodeforcesSubmissionsTwiceAndPreservesHistoryOnDisconnect() throws Exception {
        profile(""); history();
        long id = body(connect("CODEFORCES")).get("id").asLong();
        String base = PATH+"/"+id;
        String path = base+"/import-submissions";
        send(post(path), user()).andExpect(status().isNotFound());
        send(post(path), owner).andExpect(status().isTooManyRequests());
        for (int i = 0; i < 2; i++) {
            upstream.reset();
            allowSync(id);
            reply(HISTORY, """
                    {"status":"OK","result":[{"id":246,"verdict":"OK","programmingLanguage":"Java",
                    "creationTimeSeconds":1700000000,"problem":{"contestId":918273,"index":"A","name":"CI Topic Test","tags":["dp"]}},
                    {"id":247,"verdict":"TESTING"}]}
                    """);
            send(post(path), owner).andExpect(status().isOk()).andExpect(jsonPath("$.imported").value(1-i))
                    .andExpect(jsonPath("$.duplicates").value(i)).andExpect(jsonPath("$.skipped").value(1));
        }
        send(delete(base),owner).andExpect(status().isNoContent());
        var list = body(send(get("/api/submissions").param("topic","Dynamic Programming"),owner));
        assertThat(list.get("totalItems").asInt()).isOne();
        send(get("/api/submissions/"+list.at("/items/0/id").asLong()),owner).andExpect(jsonPath("$.sourceCode").isEmpty());
    }

    @Test void importsMoreThanFiftyCodeforcesSubmissions() throws Exception {
        profile(""); history();
        long id=body(connect("CODEFORCES")).get("id").asLong();
        allowSync(id); upstream.reset();
        var rows=new java.util.ArrayList<Map<String,Object>>();
        for(int i=1;i<=55;i++) rows.add(Map.of("id",i,"verdict","OK","programmingLanguage","Java", "creationTimeSeconds",1700000000+i,
                "problem",Map.of("contestId",4,"index","A","name","Watermelon","tags",java.util.List.of())));
        reply(HISTORY,json.writeValueAsString(Map.of("status","OK","result",rows)));
        send(post(PATH+"/"+id+"/import-submissions"),owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(55)).andExpect(jsonPath("$.truncated").value(false));
    }

    @Test void browserHistoryRequiresVerifiedOwnerAndDeduplicates() throws Exception {
        profile(""); history();
        var account = body(connect("CODEFORCES"));
        long id = account.get("id").asLong();
        var entry = new java.util.HashMap<String,Object>(Map.of("platform","CODEFORCES", "platformProblemId","223339C",
                "title","C - Print from N to 1", "problemUrl","https://codeforces.com/gym/223339/problem/C",
                "language","C++", "status","ACCEPTED", "externalSubmissionId","339060341",
                "submittedAt","2025-09-17T10:34:00Z"));
        String path = PATH+"/"+id+"/import-browser-history";
        var request = Map.of("username","sample", "submissions",java.util.List.of(entry));
        send(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request)),owner).andExpect(status().isForbidden());
        upstream.reset(); profile(account.get("verificationCode").asText());
        send(post(PATH+"/"+id+"/verify"),owner).andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));
        send(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request)),user()).andExpect(status().isNotFound());
        for (int i=0;i<2;i++) send(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request)),owner)
                .andExpect(status().isOk()).andExpect(jsonPath("$.imported").value(1-i)).andExpect(jsonPath("$.duplicates").value(i));
        entry.put("sourceCode","private source");
        send(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request)),owner).andExpect(status().isBadRequest());
    }

    @Test void verifiedBrowserHistoryCorrectsPreviouslyCapturedTimestamp() throws Exception {
        profile(""); history();
        var account=body(connect("CODEFORCES")); long id=account.get("id").asLong();
        upstream.reset(); profile(account.get("verificationCode").asText());
        send(post(PATH+"/"+id+"/verify"),owner).andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));
        var entry=new java.util.HashMap<String,Object>(Map.of("platform","CODEFORCES","platformProblemId","223339C",
                "title","Print from N to 1","problemUrl","https://codeforces.com/gym/223339/problem/C",
                "language","C++","status","ACCEPTED","externalSubmissionId","339060341","submittedAt","2025-09-18T10:34:00Z"));
        entry.put("sourceCode","int main() {}");
        send(post("/api/submissions").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(entry)),owner).andExpect(status().isCreated());
        entry.remove("sourceCode"); entry.put("submittedAt","2025-09-17T10:34:00Z");
        send(post(PATH+"/"+id+"/import-browser-history").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("username","sample","submissions",java.util.List.of(entry)))),owner)
                .andExpect(status().isOk()).andExpect(jsonPath("$.duplicates").value(1));
        var list=body(send(get("/api/submissions").param("platform","CODEFORCES"),owner));
        assertThat(list.path("totalItems").asInt()).isEqualTo(1);
        assertThat(list.at("/items/0/submittedAt").asText()).isEqualTo("2025-09-17T10:34:00Z");
        send(get("/api/activity/heatmap").param("year","2025").param("platform","CODEFORCES"),owner)
                .andExpect(jsonPath("$[0].date").value("2025-09-17")).andExpect(jsonPath("$[0].total").value(1));
    }

    @Test void duplicateOwnershipAndDisconnect() throws Exception {
        var account = body(connect("HACKERRANK").andExpect(status().isCreated()).andExpect(jsonPath("$.importedTotal").isEmpty()));
        connect("HACKERRANK").andExpect(status().isConflict());
        String base = PATH+"/"+account.get("id").asLong();
        String other = user();
        send(get(PATH),other).andExpect(jsonPath("$.length()").value(0));
        send(post(base+"/verify"),other).andExpect(status().isNotFound());
        send(post(base+"/sync"),other).andExpect(status().isNotFound());
        send(delete(base),other).andExpect(status().isNotFound());
        reply("https://www.hackerrank.com/rest/contests/master/hackers/sample/profile", "{\"model\":{\"username\":\"sample\",\"short_bio\":\"\"}}");
        send(post(base+"/verify"),owner).andExpect(jsonPath("$.verificationStatus").value("NOT_VERIFIED"));
        send(delete(base),owner).andExpect(status().isNoContent());
        send(get(PATH),owner).andExpect(jsonPath("$.length()").value(0));
    }

    @Test void hackerrankVerifiesPublicProfileCode() throws Exception {
        var account=body(connect("HACKERRANK"));
        String url="https://www.hackerrank.com/rest/contests/master/hackers/sample/profile";
        reply(url,"{\"model\":{\"username\":\"sample\",\"short_bio\":\""+account.get("verificationCode").asText()+"\"}}");
        send(post(PATH+"/"+account.get("id").asLong()+"/verify"),owner).andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));
    }

    @Test void hackerrankBadgeProgressIsOwnerOnlyAndDoesNotAggregateBadges() throws Exception {
        var account=body(connect("HACKERRANK"));
        String path=PATH+"/"+account.get("id").asLong()+"/hackerrank-badges";
        send(get(path),user()).andExpect(status().isNotFound());
        reply("https://www.hackerrank.com/rest/hackers/sample/badges", "{\"status\":true,\"models\":[{\"badge_name\":\"Problem Solving\",\"solved\":3},{\"badge_name\":\"Java\",\"solved\":2}]}");
        send(get(path),owner).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].badge").value("Problem Solving")).andExpect(jsonPath("$[0].solved").value(3))
                .andExpect(jsonPath("$[1].solved").value(2));
    }

    @Test void hackerrankRejectsMalformedBadgeProgress() throws Exception {
        var account=body(connect("HACKERRANK"));
        reply("https://www.hackerrank.com/rest/hackers/sample/badges", "{\"status\":true,\"models\":[{\"badge_name\":\"Java\",\"solved\":\"unknown\"}]}");
        send(get(PATH+"/"+account.get("id").asLong()+"/hackerrank-badges"),owner).andExpect(status().isBadGateway());
    }

    @Test void hackerrankHistoryCountsDistinctChallengesAcrossPagesAndChecksOwnership() throws Exception {
        var account=body(connect("HACKERRANK"));
        String path=PATH+"/"+account.get("id").asLong()+"/hackerrank-challenges";
        send(get(path),user()).andExpect(status().isNotFound());
        reply("https://www.hackerrank.com/rest/hackers/sample/recent_challenges?limit=100&response_version=v2",
                "{\"models\":[{\"ch_slug\":\"first\"},{\"ch_slug\":\"second\"}],\"last_page\":false,\"cursor\":\"next\"}");
        reply("https://www.hackerrank.com/rest/hackers/sample/recent_challenges?limit=100&response_version=v2&cursor=next",
                "{\"models\":[{\"ch_slug\":\"first\"},{\"ch_slug\":\"third\"}],\"last_page\":true}");
        send(get(path),owner).andExpect(status().isOk()).andExpect(jsonPath("$.distinctChallenges").value(3));
    }

    @Test void hackerrankHistoryRejectsIncompletePagination() throws Exception {
        var account=body(connect("HACKERRANK"));
        reply("https://www.hackerrank.com/rest/hackers/sample/recent_challenges?limit=100&response_version=v2",
                "{\"models\":[{\"ch_slug\":\"first\"}],\"last_page\":false}");
        send(get(PATH+"/"+account.get("id").asLong()+"/hackerrank-challenges"),owner).andExpect(status().isBadGateway());
    }

    @Test void hackerrankRejectsMismatchedProfileAndPreservesUnverified() throws Exception {
        var account=body(connect("HACKERRANK"));
        reply("https://www.hackerrank.com/rest/contests/master/hackers/sample/profile","{\"model\":{\"username\":\"other\",\"short_bio\":\""+account.get("verificationCode").asText()+"\"}}");
        send(post(PATH+"/"+account.get("id").asLong()+"/verify"),owner).andExpect(status().isBadGateway());
        assertThat(body(send(get(PATH),owner)).get(0).get("verificationStatus").asText()).isEqualTo("NOT_VERIFIED");
    }

    @Test void gfgVerifiesItsProfileName() throws Exception {
        reply(GFG, "{\"data\":{\"total_problems_solved\":0}}");
        reply("https://practiceapi.geeksforgeeks.org/api/v1/user/problems/submissions/", "{\"status\":\"success\",\"result\":{}}");
        var gfg = body(connect("GFG"));
        upstream.reset();
        reply(GFG, "{\"data\":{\"name\":\"Sample "+gfg.get("verificationCode").asText()+"\"}}");
        send(post(PATH+"/"+gfg.get("id")+"/verify"),owner).andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));
    }

    @Test void gfgImportsTotalAndPreservesItOnFailure() throws Exception {
        reply(GFG, "{\"data\":{\"total_problems_solved\":42}}");
        reply("https://practiceapi.geeksforgeeks.org/api/v1/user/problems/submissions/", "{\"status\":\"success\",\"result\":{}}");
        var account = body(connect("GFG").andExpect(status().isCreated())
                .andExpect(jsonPath("$.importedTotal").value(42)).andExpect(jsonPath("$.importedEasy").isEmpty()));
        long id = account.get("id").asLong();
        allowSync(id);
        upstream.reset();
        reply(GFG, "{\"data\":{}}");
        send(post(PATH+"/"+id+"/sync"), owner).andExpect(status().isOk())
                .andExpect(jsonPath("$.connectionStatus").value("ERROR"))
                .andExpect(jsonPath("$.importedTotal").value(42));
    }

    @Test void gfgImportsDifficultyOnlyWhenGroupsMatchTotal() throws Exception {
        String submissions = "https://practiceapi.geeksforgeeks.org/api/v1/user/problems/submissions/";
        reply(GFG, "{\"data\":{\"total_problems_solved\":4}}");
        reply(submissions, "{\"status\":\"success\",\"result\":{\"Basic\":{\"1\":{}},\"Easy\":{\"2\":{},\"3\":{}},\"Medium\":{\"4\":{}}}}");
        var account = body(connect("GFG").andExpect(status().isCreated()).andExpect(jsonPath("$.importedTotal").value(4))
                .andExpect(jsonPath("$.importedEasy").value(2)).andExpect(jsonPath("$.importedMedium").value(1))
                .andExpect(jsonPath("$.importedHard").value(0)));
        long id = account.get("id").asLong();
        allowSync(id);
        upstream.reset();
        reply(GFG, "{\"data\":{\"total_problems_solved\":4}}");
        reply(submissions, "{\"status\":\"success\",\"result\":{\"Easy\":{\"2\":{}}}}");
        send(post(PATH+"/"+id+"/sync"),owner).andExpect(jsonPath("$.importedTotal").value(4))
                .andExpect(jsonPath("$.importedEasy").isEmpty());
    }

    @Test void codechefConnectionsImportPublicStats() throws Exception {
        reply("https://www.codechef.com/users/sample", "<section class='problems-solved'><h3>Total Problems Solved: 41</h3></section>");
        send(post(PATH+"/connect").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("platform","CODECHEF","username","sample"))),owner)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.importedTotal").value(41));
    }

    @Test void leetcodeReadsCountsAndVerifiesWithBio() throws Exception {
        String format = "{\"data\":{\"matchedUser\":{\"username\":\"sample\",\"profile\":{\"aboutMe\":\"%s\"},"
                + "\"submitStats\":{\"acSubmissionNum\":[{\"difficulty\":\"All\",\"count\":8},{\"difficulty\":\"Hard\",\"count\":0}]}}}}";
        reply(LEET,format.formatted(""));
        var a = body(connect("LEETCODE").andExpect(status().isCreated()).andExpect(jsonPath("$.importedTotal").value(8))
                .andExpect(jsonPath("$.importedHard").value(0)).andExpect(jsonPath("$.importedEasy").isEmpty()));
        upstream.reset();
        reply(LEET,format.formatted(a.get("verificationCode").asText()));
        send(post(PATH+"/"+a.get("id")+"/verify"),owner).andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));
    }
    @Test void leetcodeHandlesUnavailableStatsAndUnknownUsername() throws Exception {
        reply(LEET,"{\"data\":{\"matchedUser\":null}}");
        reply(LEET,"{\"data\":{\"matchedUser\":{\"username\":\"sample\"}}}");
        connect("LEETCODE").andExpect(status().isBadRequest());
        connect("LEETCODE").andExpect(status().isCreated()).andExpect(jsonPath("$.importedTotal").isEmpty())
                .andExpect(jsonPath("$.connectionStatus").value("ERROR"));
    }
    @Test void codeforcesProfileTotalRequiresVerifiedMatchingAccount() throws Exception {
        profile(""); history();
        var account=body(connect("CODEFORCES"));
        String payload=json.writeValueAsString(Map.of("username","sample","total",39));
        send(post(PATH+"/codeforces/profile-count").contentType(MediaType.APPLICATION_JSON).content(payload),owner)
                .andExpect(status().isForbidden());
        upstream.reset();profile(account.get("verificationCode").asText());
        send(post(PATH+"/"+account.get("id").asLong()+"/verify"),owner).andExpect(status().isOk());
        send(post(PATH+"/codeforces/profile-count").contentType(MediaType.APPLICATION_JSON).content(payload),owner)
                .andExpect(status().isOk()).andExpect(jsonPath("$.profileSolvedTotal").value(39))
                .andExpect(jsonPath("$.importedTotal").value(2));
        send(post(PATH+"/codeforces/profile-count").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("username","someone-else","total",39))),owner).andExpect(status().isForbidden());
        send(post(PATH+"/codeforces/profile-count").contentType(MediaType.APPLICATION_JSON).content(payload),user()).andExpect(status().isNotFound());
    }

}
