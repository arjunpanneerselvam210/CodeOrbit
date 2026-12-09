package com.codeorbit.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.http.MediaType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class PortfolioIntegrationTest {
 @Autowired MockMvc mvc; @Autowired ObjectMapper json; @Autowired JdbcTemplate db; @Autowired RestTemplate http;
 @Test void publicProfileEnforcesVisibilityAndExcludesPrivateData() throws Exception {
  var registration=Map.of("fullName","Portfolio User","username","portfoliotest","email","private@example.test","password","test-password","confirmPassword","test-password");
  var response=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(registration))).andExpect(status().isCreated()).andExpect(jsonPath("$.user.phone").doesNotExist()).andReturn();
  db.update("update users set email_verified=true where email=?","private@example.test");
  String token=json.readTree(response.getResponse().getContentAsByteArray()).path("accessToken").asText();
  com.codeorbit.TestPlatforms.connect(db,json.readTree(response.getResponse().getContentAsByteArray()).path("user").path("id").asLong(),com.codeorbit.platform.Platform.LEETCODE);
  mvc.perform(get("/api/users/me").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.phone").doesNotExist());
  var submission=Map.of("platform","LEETCODE","platformProblemId","private-test","title","Test problem","problemUrl","https://leetcode.com/problems/test/","language","Java","status","ACCEPTED","sourceCode","private_source_secret","externalSubmissionId","private-event","skipAutoSync",true);
  mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(submission))).andExpect(status().isCreated());
  mvc.perform(get("/api/users/portfoliotest/profile")).andExpect(status().isOk());
  mvc.perform(get("/api/users/portfoliotest/avatar")).andExpect(status().isNotFound());
  var visible=Map.of("accountType","PUBLIC","searchable",true,"location","ONLY_ME","socialLinks","EVERYONE","platformStats","EVERYONE","heatmap","EVERYONE","learningProgress","EVERYONE","topics","EVERYONE","githubSolutions","EVERYONE","followLists","EVERYONE");
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(visible))).andExpect(status().isOk()).andExpect(jsonPath("$.accountType").value("PUBLIC"));
  var publicBody=mvc.perform(get("/api/users/portfoliotest/profile")).andExpect(status().isOk()).andExpect(jsonPath("$.stats").exists()).andExpect(jsonPath("$.activitySource").value("SELF_REPORTED")).andReturn().getResponse().getContentAsString();
  assertThat(publicBody).doesNotContain("private@example.test","1234567890","password","token","sourceCode","private_source_secret","private-event","userId");
  var hidden=Map.of("accountType","PUBLIC","searchable",true,"location","ONLY_ME","socialLinks","EVERYONE","platformStats","ONLY_ME","heatmap","ONLY_ME","learningProgress","ONLY_ME","topics","ONLY_ME","githubSolutions","ONLY_ME","followLists","EVERYONE");
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(hidden))).andExpect(status().isOk());
  mvc.perform(get("/api/users/portfoliotest/profile")).andExpect(status().isOk()).andExpect(jsonPath("$.stats").doesNotExist()).andExpect(jsonPath("$.heatmap").doesNotExist()).andExpect(jsonPath("$.githubSolutions").doesNotExist());
  mvc.perform(get("/api/users/me/privacy")).andExpect(status().isUnauthorized());
 }
 @Test void portfolioOnlyExposesSolutionsFromConfirmedPublicRepositories() throws Exception {
  var fields=Map.of("fullName","Link Test","username","portfoliolinks","email","links@example.test","password","test-password","confirmPassword","test-password");
  var session=json.readTree(mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
  db.update("update users set email_verified=true where email=?","links@example.test");
  String token=session.path("accessToken").asText();
  com.codeorbit.TestPlatforms.connect(db,session.path("user").path("id").asLong(),com.codeorbit.platform.Platform.LEETCODE);
  var input=Map.of("platform","LEETCODE","platformProblemId","link-test","title","Example","problemUrl","https://leetcode.com/problems/test/","language","Java","status","ACCEPTED","sourceCode","secret source","externalSubmissionId","link-event","skipAutoSync",true);
  var saved=json.readTree(mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(input))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
  long submission=saved.path("submission").path("id").asLong();
  db.update("insert into github_repositories (selected,default_branch,owner_login,repository_name,repository_url) values (false,'main','example','repo','https://github.com/example/repo')");
  long repo=db.queryForObject("select id from github_repositories where owner_login='example' and repository_name='repo'",Long.class);
  db.update("insert into github_sync_records (retry_count,solution_written,submission_id,repository_id,sync_status,commit_url,synced_at) values (0,true,?,?,'SYNCED','https://github.com/example/repo/commit/abcdef0123456789',current_timestamp)",submission,repo);
  var visible=Map.of("accountType","PUBLIC","searchable",true,"location","ONLY_ME","socialLinks","EVERYONE","platformStats","ONLY_ME","heatmap","ONLY_ME","learningProgress","ONLY_ME","topics","ONLY_ME","githubSolutions","EVERYONE","followLists","EVERYONE");
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(visible))).andExpect(status().isOk());
  var upstream=MockRestServiceServer.bindTo(http).build();
  upstream.expect(requestTo("https://api.github.com/repos/example/repo")).andRespond(withSuccess("{\"private\":true,\"html_url\":\"https://github.com/example/repo\"}",MediaType.APPLICATION_JSON));
  mvc.perform(get("/api/users/portfoliolinks/profile")).andExpect(jsonPath("$.githubSolutions.length()").value(0));upstream.verify();
  upstream.reset();
  upstream.expect(requestTo("https://api.github.com/repos/example/repo")).andRespond(withSuccess("{\"private\":false,\"html_url\":\"https://github.com/example/repo\"}",MediaType.APPLICATION_JSON));
  String body=mvc.perform(get("/api/users/portfoliolinks/profile")).andExpect(jsonPath("$.githubSolutions.length()").value(1)).andReturn().getResponse().getContentAsString();
  assertThat(body).contains("https://github.com/example/repo/commit/abcdef0123456789").doesNotContain("secret source");upstream.verify();
  var friendFields=Map.of("fullName","Commit Follower","username","commit_follower","email","commit-follower@example.test","password","test-password","confirmPassword","test-password");
  var friend=json.readTree(mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(friendFields))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray());
  db.update("update users set email_verified=true where email=?","commit-follower@example.test");
  String friendToken=friend.path("accessToken").asText();
  mvc.perform(post("/api/users/portfoliolinks/follow").header("Authorization","Bearer "+friendToken)).andExpect(status().isOk());
  var privacy=new java.util.HashMap<String,Object>(visible);privacy.put("githubSolutions","ONLY_ME");
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(privacy))).andExpect(status().isOk());
  upstream.reset();
  upstream.expect(requestTo("https://api.github.com/repos/example/repo")).andRespond(withSuccess("{\"private\":true,\"html_url\":\"https://github.com/example/repo\"}",MediaType.APPLICATION_JSON));
  mvc.perform(get("/api/users/portfoliolinks/profile").header("Authorization","Bearer "+friendToken)).andExpect(jsonPath("$.submissionHistory.length()").value(0));upstream.verify();
  upstream.reset();
  upstream.expect(requestTo("https://api.github.com/repos/example/repo")).andRespond(withSuccess("{\"private\":false,\"html_url\":\"https://github.com/example/repo\"}",MediaType.APPLICATION_JSON));
  String friendBody=mvc.perform(get("/api/users/portfoliolinks/profile").header("Authorization","Bearer "+friendToken)).andExpect(jsonPath("$.submissionHistory[0].title").value("Example")).andExpect(jsonPath("$.submissionHistory[0].commitUrl").value("https://github.com/example/repo/commit/abcdef0123456789")).andReturn().getResponse().getContentAsString();
  assertThat(friendBody).doesNotContain("secret source");upstream.verify();
  privacy.put("showSubmissionHistory",false);
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(privacy))).andExpect(status().isOk());
  mvc.perform(get("/api/users/portfoliolinks/profile").header("Authorization","Bearer "+friendToken)).andExpect(jsonPath("$.submissionHistory").doesNotExist());
 }
}
