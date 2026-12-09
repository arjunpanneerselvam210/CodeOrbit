package com.codeorbit.social;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
class SocialIntegrationTest {
 @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired com.codeorbit.user.UserRepository users;@Autowired org.springframework.jdbc.core.JdbcTemplate db;
 private String register(String name) throws Exception {var f=Map.of("username",name,"fullName",name,"email",name+"@example.test","password","test-password","confirmPassword","test-password");var result=json.readTree(mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(f))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("accessToken").asText();var user=users.findByEmail(name+"@example.test").orElseThrow();user.setEmailVerified(true);users.saveAndFlush(user);return result;}
 @Test void submissionHistoryDefaultsToFollowersAndCanBeDisabled() throws Exception {
  String owner=register("history_owner"), follower=register("history_follower"), stranger=register("history_stranger");
  mvc.perform(get("/api/users/me/privacy").header("Authorization","Bearer "+owner)).andExpect(jsonPath("$.searchable").value(true)).andExpect(jsonPath("$.showSubmissionHistory").value(true));
  mvc.perform(get("/api/users/history_owner/profile").header("Authorization","Bearer "+stranger)).andExpect(jsonPath("$.submissionHistory").doesNotExist());
  mvc.perform(post("/api/users/history_owner/follow").header("Authorization","Bearer "+follower)).andExpect(status().isOk());
  mvc.perform(get("/api/users/history_owner/profile").header("Authorization","Bearer "+follower)).andExpect(jsonPath("$.submissionHistory").isArray());
  mvc.perform(get("/api/users/history_owner/profile").param("preview","true").header("Authorization","Bearer "+owner)).andExpect(jsonPath("$.submissionHistory").doesNotExist());
  var settings=json.readValue(mvc.perform(get("/api/users/me/privacy").header("Authorization","Bearer "+owner)).andReturn().getResponse().getContentAsString(),Map.class);
  settings.put("showSubmissionHistory",false);
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(settings))).andExpect(status().isOk());
  mvc.perform(get("/api/users/history_owner/profile").header("Authorization","Bearer "+follower)).andExpect(jsonPath("$.submissionHistory").doesNotExist()).andExpect(jsonPath("$.githubSolutions").doesNotExist());
 }
 @Test void everySectionCanBeHiddenFromAStranger() throws Exception {
  String owner=register("privacy_owner"),stranger=register("privacy_viewer");
  var sections=List.of("location","socialLinks","platformStats","heatmap","learningProgress","topics","githubSolutions","followLists");
  var settings=new HashMap<String,Object>();settings.put("accountType","PUBLIC");settings.put("searchable",true);for(var section:sections)settings.put(section,"EVERYONE");
  for(var section:sections){settings.put(section,"ONLY_ME");mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(settings))).andExpect(status().isOk());
   var response=json.readTree(mvc.perform(get("/api/users/privacy_owner/profile").header("Authorization","Bearer "+stranger)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
   assertThat(response.path("lockedSections").toString()).contains("\""+section+"\"");
   if(!Set.of("heatmap","learningProgress","followLists").contains(section))assertThat(response.has(section)).as(section).isFalse();
   if(section.equals("platformStats"))assertThat(response.has("stats")).isFalse();
   if(section.equals("heatmap"))mvc.perform(get("/api/users/privacy_owner/heatmap").param("year","2026").header("Authorization","Bearer "+stranger)).andExpect(status().isForbidden());
   if(section.equals("learningProgress"))mvc.perform(get("/api/users/privacy_owner/learning-progress").header("Authorization","Bearer "+stranger)).andExpect(status().isForbidden());
   if(section.equals("followLists"))mvc.perform(get("/api/users/privacy_owner/followers").header("Authorization","Bearer "+stranger)).andExpect(status().isForbidden());
   settings.put(section,"EVERYONE");
  }
 }
 @Test void privateFollowAndPrivacy() throws Exception {
  String alice=register("alice_social"),bob=register("bob_social"),eve=register("eve_social");
  var settings=Map.of("accountType","PRIVATE","searchable",true,"location","ONLY_ME","socialLinks","EVERYONE","platformStats","FOLLOWERS","heatmap","FOLLOWERS","learningProgress","FOLLOWERS","topics","FOLLOWERS","githubSolutions","ONLY_ME","followLists","FOLLOWERS");
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+alice).contentType("application/json").content(json.writeValueAsBytes(settings))).andExpect(status().isOk());
  var body=mvc.perform(get("/api/users/alice_social/profile")).andExpect(status().isOk()).andExpect(jsonPath("$.stats").doesNotExist()).andExpect(jsonPath("$.socialLinks").doesNotExist()).andReturn().getResponse().getContentAsString();
  assertThat(body).doesNotContain("email","phone","sourceCode","password","token");
  mvc.perform(post("/api/users/alice_social/follow").header("Authorization","Bearer "+bob)).andExpect(status().isOk()).andExpect(jsonPath("$.relationship").value("PENDING"));
  mvc.perform(get("/api/users/alice_social/profile").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.stats").doesNotExist());
  var req=json.readTree(mvc.perform(get("/api/follows/requests").header("Authorization","Bearer "+alice)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());long id=req.get(0).path("id").asLong();
  mvc.perform(post("/api/follows/requests/"+id+"/accept").header("Authorization","Bearer "+eve)).andExpect(status().isNotFound());
  mvc.perform(post("/api/follows/requests/"+id+"/accept").header("Authorization","Bearer "+alice)).andExpect(status().isOk());
  mvc.perform(get("/api/users/alice_social/profile").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.stats").exists()).andExpect(jsonPath("$.location").doesNotExist());
  mvc.perform(get("/api/users/alice_social/heatmap").param("year","2026")).andExpect(status().isForbidden());
  mvc.perform(get("/api/users/alice_social/heatmap").param("year","2026").header("Authorization","Bearer "+bob)).andExpect(status().isOk());
  mvc.perform(post("/api/users/alice_social/follow").header("Authorization","Bearer "+alice)).andExpect(status().isBadRequest());
  mvc.perform(get("/api/users/search").param("q","ALICE_").header("Authorization","Bearer "+bob)).andExpect(status().isOk()).andExpect(jsonPath("$[0].username").value("alice_social"));
  mvc.perform(get("/api/users/alice_social/profile").param("preview","true").header("Authorization","Bearer "+alice)).andExpect(jsonPath("$.stats").doesNotExist());
  mvc.perform(get("/api/users/alice_social/profile").param("preview","true").header("Authorization","Bearer "+bob)).andExpect(status().isForbidden());
  mvc.perform(get("/api/users/alice_social/heatmap").param("year","2026").param("preview","true").header("Authorization","Bearer "+alice)).andExpect(status().isForbidden());
  mvc.perform(get("/api/users/alice_social/learning-progress").param("preview","true").header("Authorization","Bearer "+alice)).andExpect(status().isForbidden());
  mvc.perform(get("/api/users/alice_social/heatmap").param("year","2026").param("preview","true").header("Authorization","Bearer "+bob)).andExpect(status().isForbidden());
  mvc.perform(delete("/api/users/me/followers/bob_social").header("Authorization","Bearer "+alice)).andExpect(status().isOk());
  mvc.perform(get("/api/users/alice_social/profile").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.relationship").value("NONE"));
  mvc.perform(post("/api/users/alice_social/follow").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.relationship").value("PENDING"));
  mvc.perform(delete("/api/users/alice_social/follow").header("Authorization","Bearer "+bob)).andExpect(status().isOk());
  mvc.perform(post("/api/users/alice_social/follow").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.relationship").value("PENDING"));
  var publicSettings=new java.util.HashMap<>(settings);publicSettings.put("accountType","PUBLIC");publicSettings.put("searchable",false);
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+alice).contentType("application/json").content(json.writeValueAsBytes(publicSettings))).andExpect(status().isOk());
  mvc.perform(get("/api/users/alice_social/profile").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.relationship").value("FOLLOWING"));
  mvc.perform(get("/api/users/search").param("q","alice").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.length()").value(0));
  mvc.perform(delete("/api/users/alice_social/follow").header("Authorization","Bearer "+bob)).andExpect(status().isOk());
  mvc.perform(post("/api/users/alice_social/follow").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.relationship").value("FOLLOWING"));
  mvc.perform(post("/api/users/alice_social/follow").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.relationship").value("FOLLOWING"));
  mvc.perform(post("/api/users/alice_social/follow").header("Authorization","Bearer "+eve)).andExpect(jsonPath("$.relationship").value("FOLLOWING"));
  mvc.perform(get("/api/users/alice_social/followers").param("sort","name").param("size","1").param("page","0").header("Authorization","Bearer "+alice)).andExpect(jsonPath("$[0].username").value("bob_social"));
  mvc.perform(get("/api/users/alice_social/followers").param("sort","name").param("size","1").param("page","1").header("Authorization","Bearer "+alice)).andExpect(jsonPath("$[0].username").value("eve_social"));
  mvc.perform(get("/api/users/alice_social/followers").header("Authorization","Bearer "+alice)).andExpect(status().isOk()).andExpect(jsonPath("$[0].username").value("bob_social"));
  mvc.perform(get("/api/users/alice_social/followers").param("sort","recent").header("Authorization","Bearer "+alice)).andExpect(status().isOk()).andExpect(jsonPath("$[0].username").value("bob_social"));
  mvc.perform(get("/api/users/alice_social/followers").param("sort","solved").header("Authorization","Bearer "+alice)).andExpect(status().isBadRequest());
  mvc.perform(get("/api/users/search").param("q","b").header("Authorization","Bearer "+bob)).andExpect(status().isBadRequest());
  mvc.perform(get("/api/users/search").param("q","bo%").header("Authorization","Bearer "+alice)).andExpect(jsonPath("$.length()").value(0));
  mvc.perform(get("/api/users/search").param("q","bob").header("Authorization","Bearer "+bob)).andExpect(jsonPath("$.length()").value(0));
  mvc.perform(get("/api/users/search").param("q","bob").header("Authorization","Bearer "+alice)).andExpect(jsonPath("$[0].username").value("bob_social")).andExpect(jsonPath("$[0].email").doesNotExist());
 }
}
