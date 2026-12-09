package com.codeorbit.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class EmailVerificationIntegrationTest {
 @Autowired MockMvc mvc; @Autowired ObjectMapper json; @Autowired org.springframework.jdbc.core.JdbcTemplate db; @MockitoBean VerificationMailSender sender;
 @Test void verificationIsSingleUseAndEnablesSocialAccess() throws Exception {
  var body=Map.of("username","verify_user","fullName","Verify User","email","verify@example.test","password","test-password","confirmPassword","test-password");
  var result=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(body))).andExpect(status().isCreated()).andExpect(jsonPath("$.user.emailVerified").value(false)).andReturn();
  String access=json.readTree(result.getResponse().getContentAsByteArray()).path("accessToken").asText();
  verify(sender,never()).send(anyString(),anyString());
  mvc.perform(post("/api/auth/resend-verification").header("Authorization","Bearer "+access)).andExpect(status().isNoContent());
  var link=ArgumentCaptor.forClass(String.class);verify(sender).send(eq("verify@example.test"),link.capture());
  String token=link.getValue().split("token=")[1];assertThat(token).matches("[A-Za-z0-9_-]{43}");
  var privacy=Map.of("accountType","PUBLIC","searchable",true,"location","ONLY_ME","socialLinks","EVERYONE","platformStats","EVERYONE","heatmap","EVERYONE","learningProgress","EVERYONE","topics","EVERYONE","githubSolutions","EVERYONE","followLists","EVERYONE");
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+access).contentType("application/json").content(json.writeValueAsBytes(privacy))).andExpect(status().isOk());
  byte[] request=json.writeValueAsBytes(Map.of("token",token));
  mvc.perform(post("/api/auth/verify-email").contentType("application/json").content(request)).andExpect(status().isNoContent());
  mvc.perform(post("/api/auth/verify-email").contentType("application/json").content(request)).andExpect(status().isBadRequest());
  mvc.perform(get("/api/users/me").header("Authorization","Bearer "+access)).andExpect(jsonPath("$.emailVerified").value(true));
  mvc.perform(put("/api/users/me/privacy").header("Authorization","Bearer "+access).contentType("application/json").content(json.writeValueAsBytes(privacy))).andExpect(status().isOk());
 }
 @Test void expiredLinkAndUnverifiedFollowAreRejected() throws Exception {
  var target=Map.of("username","verify_target","fullName","Target","email","target@example.test","password","test-password","confirmPassword","test-password");
  mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(target))).andExpect(status().isCreated());
  var applicant=Map.of("username","verify_follower","fullName","Follower","email","follower@example.test","password","test-password","confirmPassword","test-password");
  var result=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(applicant))).andExpect(status().isCreated()).andReturn();
  String access=json.readTree(result.getResponse().getContentAsByteArray()).path("accessToken").asText();
  mvc.perform(post("/api/users/verify_target/follow").header("Authorization","Bearer "+access)).andExpect(status().isForbidden());
  mvc.perform(post("/api/auth/resend-verification").header("Authorization","Bearer "+access)).andExpect(status().isNoContent());
  var link=ArgumentCaptor.forClass(String.class);verify(sender).send(eq("follower@example.test"),link.capture());
  String token=link.getValue().split("token=")[1];
  db.update("update email_verification_tokens set expires_at=? where token_hash=?",java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(10)),JwtUtil.hash(token));
  mvc.perform(post("/api/auth/verify-email").contentType("application/json").content(json.writeValueAsBytes(Map.of("token",token)))).andExpect(status().isBadRequest());
 }
}
