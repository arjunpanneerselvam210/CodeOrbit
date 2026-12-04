package com.codeorbit.notification;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties={"app.vapid-public-key=test","app.vapid-private-key=test","app.vapid-subject=mailto:test@example.com"}) @AutoConfigureMockMvc
class PushIntegrationTest {
 @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired PushService push;@Autowired JdbcTemplate db;@Autowired ReminderScheduler scheduler;
 @MockitoBean PushGateway gateway;
 @Test void removesExpiredSubscription() throws Exception {
  var fields=Map.of("username","pushverify","fullName","Push Test","email","pushverify@example.test","password","test-password","confirmPassword","test-password");
  var response=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andExpect(status().isCreated()).andReturn();
  var session=json.readTree(response.getResponse().getContentAsByteArray());long id=session.path("user").path("id").asLong();String token=session.path("accessToken").asText();
  var input=Map.of("endpoint","https://fcm.googleapis.com/fcm/send/example","keys",Map.of("p256dh","key","auth","secret"));
  mvc.perform(post("/api/push/subscribe").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(input))).andExpect(status().isOk());
  when(gateway.send(anyString(),anyString(),anyString(),any(),anyString())).thenReturn(410);
  var result=push.sendToUser(id,"test","test","/dashboard");assertThat(result.expired()).isEqualTo(1);
  assertThat(db.queryForObject("select count(*) from push_subscriptions where user_id=?",Integer.class,id)).isZero();
 }
 @Test void schedulerCreatesAndSendsOnlyOneDailyReminder() throws Exception {
  var fields=Map.of("username","reminderschedule","fullName","Reminder Test","email","reminderschedule@example.test","password","test-password","confirmPassword","test-password");
  var response=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andExpect(status().isCreated()).andReturn();
  var session=json.readTree(response.getResponse().getContentAsByteArray());long id=session.path("user").path("id").asLong();String token=session.path("accessToken").asText();
  var subscription=Map.of("endpoint","https://fcm.googleapis.com/fcm/send/reminder-test","keys",Map.of("p256dh","key","auth","secret"));
  mvc.perform(post("/api/push/subscribe").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(subscription))).andExpect(status().isOk());
  var settings=Map.of("remindersEnabled",true,"reminderTime","00:00","streakAlertEnabled",false,"streakAlertTime","20:00","goalReminderEnabled",false,"timezone","UTC");
  mvc.perform(put("/api/reminder-settings").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(settings))).andExpect(status().isOk());
  when(gateway.send(anyString(),anyString(),anyString(),any(),anyString())).thenReturn(201);
  scheduler.run();scheduler.run();
  assertThat(db.queryForObject("select count(*) from notifications where user_id=? and type='DAILY_REMINDER'",Integer.class,id)).isEqualTo(1);
  verify(gateway,times(1)).send(anyString(),anyString(),anyString(),any(),contains("Keep your streak alive"));
 }
 @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="codeorbit.scheduler.live", matches="true")
 void scheduledJobRunsWithoutManualInvocation() throws Exception {
  var fields=Map.of("username","cron"+java.util.UUID.randomUUID().toString().substring(0,8),"fullName","Reminder Test",
    "email",java.util.UUID.randomUUID()+"@example.test","password","test-password","confirmPassword","test-password");
  var response=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andExpect(status().isCreated()).andReturn();
  var session=json.readTree(response.getResponse().getContentAsByteArray());long id=session.path("user").path("id").asLong();String token=session.path("accessToken").asText();
  var subscription=Map.of("endpoint","https://fcm.googleapis.com/fcm/send/cron-test","keys",Map.of("p256dh","key","auth","secret"));
  mvc.perform(post("/api/push/subscribe").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(subscription))).andExpect(status().isOk());
  when(gateway.send(anyString(),anyString(),anyString(),any(),anyString())).thenReturn(201);
  var settings=Map.of("remindersEnabled",true,"reminderTime","00:00","streakAlertEnabled",false,"streakAlertTime","20:00","goalReminderEnabled",false,"timezone","UTC");
  mvc.perform(put("/api/reminder-settings").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(settings))).andExpect(status().isOk());
  org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(75)).pollInterval(java.time.Duration.ofSeconds(2)).untilAsserted(() ->
    assertThat(db.queryForObject("select count(*) from notifications where user_id=? and type='DAILY_REMINDER'",Integer.class,id)).isEqualTo(1));
  verify(gateway,times(1)).send(anyString(),anyString(),anyString(),any(),contains("Keep your streak alive"));
 }
}
