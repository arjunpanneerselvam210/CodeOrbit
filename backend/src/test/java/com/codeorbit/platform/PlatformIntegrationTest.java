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
    static final String LEET = "https://leetcode.com/graphql";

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
            reply("https://codeforces.com/api/user.status?handle=sample&from=1&count=50", """
                    {"status":"OK","result":[{"id":246,"verdict":"OK","programmingLanguage":"Java",
                    "creationTimeSeconds":1700000000,"problem":{"contestId":4,"index":"A","name":"Watermelon","tags":["dp"]}},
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

    @Test void duplicateOwnershipAndDisconnect() throws Exception {
        var account = body(connect("GFG").andExpect(status().isCreated()).andExpect(jsonPath("$.importedTotal").isEmpty()));
        connect("GFG").andExpect(status().isConflict());
        String base = PATH+"/"+account.get("id").asLong();
        String other = user();
        send(get(PATH),other).andExpect(jsonPath("$.length()").value(0));
        send(post(base+"/verify"),other).andExpect(status().isNotFound());
        send(post(base+"/sync"),other).andExpect(status().isNotFound());
        send(delete(base),other).andExpect(status().isNotFound());
        send(post(base+"/verify"),owner).andExpect(jsonPath("$.instructions").value("Automatic verification is not available for this platform yet"));
        send(delete(base),owner).andExpect(status().isNoContent());
        send(get(PATH),owner).andExpect(jsonPath("$.length()").value(0));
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
}
