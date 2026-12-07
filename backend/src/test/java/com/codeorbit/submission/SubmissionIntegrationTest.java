package com.codeorbit.submission;

import com.fasterxml.jackson.databind.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SubmissionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired com.codeorbit.notification.ReminderProcessor reminders;
    String token;
    long user;
    String key;
    static final String PATH = "/api/submissions";
    @BeforeEach void register() throws Exception {
        key = UUID.randomUUID().toString();
        var session = account();
        token = session.get("accessToken").asText();
        user = session.path("user").get("id").asLong();
    }
    private JsonNode account() throws Exception {
        String name="s"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        var data=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testing-pass-123","confirmPassword","testing-pass-123");
        JsonNode session=body(mvc.perform(post("/api/auth/register").contentType("application/json")
                .content(json.writeValueAsBytes(data))).andExpect(status().isCreated()));
        com.codeorbit.TestPlatforms.connectAll(db,session.path("user").path("id").asLong());
        return session;
    }
    private JsonNode body(ResultActions res) throws Exception {
        return json.readTree(res.andReturn().getResponse().getContentAsByteArray());
    }
    private ResultActions call(MockHttpServletRequestBuilder request,String access) throws Exception {
        return mvc.perform(request.header("Authorization","Bearer "+access));
    }
    private Map<String,Object> input(String event,String verdict) {
        var m=new HashMap<String,Object>();
        m.put("platform","LEETCODE");m.put("platformProblemId",key);m.put("externalSubmissionId",event);
        m.put("title","Water bucket");m.put("problemUrl","https://leetcode.com/problems/water-bucket/");
        m.put("difficulty","MEDIUM");m.put("language","Java");m.put("status",verdict);m.put("sourceCode","private(); \n");
        m.put("topics",List.of("Arrays","Unrecognized Topic"));m.put("submittedAt","2025-01-01T23:30:00Z");
        return m;
    }
    private ResultActions submit(Map<String,Object> m,String access) throws Exception {
        return call(post(PATH).contentType("application/json").content(json.writeValueAsBytes(m)),access);
    }
    private int count(String sql) { return db.queryForObject(sql,Integer.class,user); }

    @Test void savingRequiresConnectedPlatform() throws Exception {
        db.update("delete from platform_accounts where user_id=? and platform='LEETCODE'",user);
        submit(input("unconnected","ACCEPTED"),token).andExpect(status().isForbidden());
    }

    @Test void retriesAndRepeatedSolvesKeepCountersAndEarliestDateCorrect() throws Exception {
        db.update("update users set timezone='Asia/Kolkata' where id=?",user);
        var one=input("one","ACCEPTED");
        JsonNode first=body(submit(one,token).andExpect(status().isCreated()).andExpect(jsonPath("$.newUniqueProblem").value(true)));
        var replay=input("one","ACCEPTED");replay.put("platformProblemId",key+"-duplicate");
        submit(replay,token).andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(true))
                .andExpect(jsonPath("$.submission.id").value(first.at("/submission/id").asLong()));
        assertThat(db.queryForObject("select count(*) from problems where platform_problem_id=?",Integer.class,key+"-duplicate")).isZero();
        submit(input("two","ACCEPTED"),token).andExpect(jsonPath("$.newUniqueProblem").value(false));
        var old=input("old","ACCEPTED");old.put("submittedAt","2024-01-01T07:00:00Z");
        submit(old,token).andExpect(status().isCreated());
        submit(input("four","WRONG_ANSWER"),token).andExpect(status().isCreated());
        assertThat(count("select count(*) from user_problems where user_id=?")).isOne();
        assertThat(count("select count(*) from submissions where user_id=?")).isEqualTo(4);
        assertThat(count("select accepted_count from daily_activities where activity_date='2025-01-02' and user_id=?")).isEqualTo(2);
        assertThat(count("select attempted_count from daily_activities where activity_date='2025-01-02' and user_id=?")).isOne();
        assertThat(db.queryForObject("select first_accepted_at from user_problems where user_id=?",java.sql.Timestamp.class,user)
                .toInstant().toString()).isEqualTo("2024-01-01T07:00:00Z");
        assertThat(db.queryForObject("select count(*) from topics where name='Unrecognized Topic'",Integer.class)).isZero();
    }
    @Test void filtersPaginationOwnershipAndValidation() throws Exception {
        var first=body(submit(input("one","ACCEPTED"),token));
        var second=input("two","WRONG_ANSWER");second.put("platformProblemId",key+"other");second.put("title","Apples");
        submit(second,token).andExpect(status().isCreated());
        call(get(PATH).param("sort","problem").param("direction","asc").param("size","1").param("page","1"),token)
                .andExpect(jsonPath("$.items[0].title").value("Water bucket")).andExpect(jsonPath("$.totalPages").value(2));
        call(get(PATH).param("search","aTeR").param("difficulty","MEDIUM").param("topic","Arrays").param("status","ACCEPTED")
                        .param("platform","LEETCODE").param("language","java").param("from","2025-01-01").param("to","2025-01-01"),token)
                .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].sourceCode").doesNotExist());
        String detail=PATH+"/"+first.at("/submission/id").asLong();
        call(get(detail),token).andExpect(jsonPath("$.sourceCode").value("private(); \n"));
        String other=account().get("accessToken").asText();
        call(get(detail),other).andExpect(status().isNotFound());
        call(get(PATH),other).andExpect(jsonPath("$.totalItems").value(0));
        var bad=input("three","ACCEPTED");bad.put("sourceCode","  ");submit(bad,token).andExpect(status().isBadRequest());
        bad.put("sourceCode","x");bad.put("problemUrl","javascript:alert(1)");submit(bad,token).andExpect(status().isBadRequest());
        bad.put("problemUrl","https://leetcode.com.attacker.example/problems/example");submit(bad,token).andExpect(status().isBadRequest());
        bad.put("problemUrl","https://codeforces.com/problemset/problem/1/A");submit(bad,token).andExpect(status().isBadRequest());
        bad.put("problemUrl","https://example@leetcode.com/problems/test");submit(bad,token).andExpect(status().isBadRequest());
        call(get(PATH).param("from","2025-01-02").param("to","2025-01-01"),token).andExpect(status().isBadRequest());
    }
    @Test void concurrentRetriesAndSharedProblemCreation() throws Exception {
        String other=account().get("accessToken").asText();
        var data=input("parallel","ACCEPTED");
        ExecutorService workers=Executors.newFixedThreadPool(3);
        CountDownLatch start=new CountDownLatch(1);
        try {
            var tasks=new ArrayList<Future<Integer>>();
            for(String access:List.of(token,other,token)) tasks.add(workers.submit(()->{
                start.await();
                return submit(data,access).andReturn().getResponse().getStatus();
            }));
            start.countDown();
            List<Integer> statuses=new ArrayList<>();
            for(var task:tasks) statuses.add(task.get(20,TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(200,201,201);
            assertThat(count("select count(*) from submissions where user_id=?")).isOne();
            assertThat(db.queryForObject("select count(*) from problems where platform_problem_id=?",Integer.class,key)).isOne();
        } finally {workers.shutdownNow();}
    }
    @Test void analyticsCountUniqueProblemsAndIsolateUsers() throws Exception {
        submit(input("analytics-1","ACCEPTED"),token).andExpect(status().isCreated());
        submit(input("analytics-2","ACCEPTED"),token).andExpect(status().isCreated());
        submit(input("analytics-3","ACCEPTED"),token).andExpect(status().isCreated());
        call(get("/api/analytics/dashboard"),token).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProblems").value(1)).andExpect(jsonPath("$.acceptedSubmissions").value(3));
        call(get("/api/activity/heatmap").param("year","2025"),token).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].total").value(3)).andExpect(jsonPath("$[0].perPlatform.LEETCODE").value(3));
        var topicData=body(call(get("/api/analytics/topics"),token).andExpect(status().isOk()));
        assertThat(topicData.path("topics").findValues("topic")).anyMatch(v -> v.asText().equals("Arrays"));
        assertThat(topicData.path("topics").findValues("count")).anyMatch(v -> v.asLong()==1);
        call(get("/api/analytics/monthly").param("year","2025"),token).andExpect(jsonPath("$[0].solved").value(1));
        call(get("/api/analytics/languages"),token).andExpect(jsonPath("$.basis").value("accepted submissions"))
                .andExpect(jsonPath("$.languages[0].percentage").value(100.0));
        call(get("/api/analytics/dashboard").param("platform","CODEFORCES"),token)
                .andExpect(jsonPath("$.totalProblems").value(0));
        String other=account().get("accessToken").asText();
        call(get("/api/analytics/dashboard"),other).andExpect(jsonPath("$.totalProblems").value(0));
        call(get("/api/activity/heatmap").param("year","2025"),other).andExpect(jsonPath("$.length()").value(0));
    }

    @Test void laterSubmissionsCannotChangeSharedProblemMetadata() throws Exception {
        var original=input("metadata-replay","ACCEPTED");
        original.remove("difficulty"); original.put("topics",List.of());
        submit(original,token).andExpect(status().isCreated());
        var enriched=input("metadata-replay","ACCEPTED");
        submit(enriched,token).andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(true));
        String other=account().get("accessToken").asText();
        var otherSubmission=input("metadata-other","ACCEPTED");
        otherSubmission.put("title","Untrusted replacement");
        submit(otherSubmission,other).andExpect(status().isCreated());
        assertThat(count("select count(*) from submissions where user_id=?")).isOne();
        call(get(PATH).param("topic","Arrays").param("difficulty","MEDIUM"),token)
                .andExpect(jsonPath("$.totalItems").value(0));
        assertThat(db.queryForObject("select title from problems where platform_problem_id=?",String.class,key)).isEqualTo("Water bucket");
    }

    @Test void replayWithMatchingSourceCorrectsHistoricalDateWithoutDuplicating() throws Exception {
        var original=input("date-correction","ACCEPTED");
        original.put("submittedAt","2025-01-02T12:00:00Z");
        submit(original,token).andExpect(status().isCreated());
        var corrected=input("date-correction","ACCEPTED");
        corrected.put("submittedAt","2025-01-01T12:00:00Z");
        submit(corrected,token).andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(true));
        assertThat(count("select count(*) from submissions where user_id=?")).isOne();
        call(get("/api/activity/heatmap").param("year","2025"),token)
                .andExpect(jsonPath("$[0].date").value("2025-01-01")).andExpect(jsonPath("$[0].total").value(1));
        assertThat(db.queryForObject("select first_accepted_at from user_problems where user_id=?",java.sql.Timestamp.class,user)
                .toInstant().toString()).isEqualTo("2025-01-01T12:00:00Z");
        var unmatched=input("date-correction","ACCEPTED");unmatched.put("sourceCode","different()");
        unmatched.put("submittedAt","2024-01-01T12:00:00Z");
        submit(unmatched,token).andExpect(status().isOk());
        assertThat(db.queryForObject("select first_accepted_at from user_problems where user_id=?",java.sql.Timestamp.class,user)
                .toInstant().toString()).isEqualTo("2025-01-01T12:00:00Z");
    }

    @Test void analyticsSeparatePlatformsAndRoundLanguagePercentages() throws Exception {
        submit(input("multi-1","ACCEPTED"),token).andExpect(status().isCreated());
        submit(input("multi-2","ACCEPTED"),token).andExpect(status().isCreated());
        var other=input("multi-3","ACCEPTED");
        other.put("platform","CODEFORCES");other.put("platformProblemId","4A");other.put("language","Python");
        other.put("problemUrl","https://codeforces.com/contest/4/problem/A");
        submit(other,token).andExpect(status().isCreated());
        call(get("/api/analytics/dashboard"),token).andExpect(jsonPath("$.totalProblems").value(2))
                .andExpect(jsonPath("$.acceptedSubmissions").value(3));
        call(get("/api/analytics/dashboard").param("platform","CODEFORCES"),token)
                .andExpect(jsonPath("$.totalProblems").value(1)).andExpect(jsonPath("$.acceptedSubmissions").value(1));
        call(get("/api/analytics/languages"),token).andExpect(jsonPath("$.languages[0].percentage").value(66.7))
                .andExpect(jsonPath("$.languages[1].percentage").value(33.3));
        call(get("/api/activity/heatmap").param("year","2025"),token)
                .andExpect(jsonPath("$[0].total").value(3)).andExpect(jsonPath("$[0].perPlatform.CODEFORCES").value(1));
    }

    @Test void goalsAndRemindersAreOwnedAndSentOnce() throws Exception {
        var body=Map.of("goalType","DAILY","targetValue",1,"startDate","2026-12-03");
        var created=body(call(post("/api/goals").contentType("application/json").content(json.writeValueAsBytes(body)),token).andExpect(status().isCreated()));
        long goalId=created.get("id").asLong();String other=account().get("accessToken").asText();
        call(delete("/api/goals/"+goalId),other).andExpect(status().isNotFound());
        var settings=Map.of("remindersEnabled",true,"reminderTime","18:00","streakAlertEnabled",false,"streakAlertTime","20:00","goalReminderEnabled",true,"timezone","UTC");
        call(put("/api/reminder-settings").contentType("application/json").content(json.writeValueAsBytes(settings)),token).andExpect(status().isOk());
        long settingsId=db.queryForObject("select id from reminder_settings where user_id=?",Long.class,user);
        var instant=java.time.Instant.parse("2026-12-03T18:05:00Z");reminders.process(settingsId,instant);reminders.process(settingsId,instant);
        call(get("/api/notifications"),token).andExpect(jsonPath("$.unread").value(2));
        call(put("/api/notifications/read-all"),token).andExpect(status().isOk());
        call(get("/api/notifications"),token).andExpect(jsonPath("$.unread").value(0));
        call(get("/api/notifications"),other).andExpect(jsonPath("$.unread").value(0));
    }

    @Test void notificationsCanOnlyBeDeletedByTheirOwner() throws Exception {
        db.update("insert into notifications (user_id, type, message, read, created_at) values (?, 'GENERAL', 'Test notification', false, current_timestamp)", user);
        long id = db.queryForObject("select id from notifications where user_id=? and message='Test notification'", Long.class, user);
        String other = account().get("accessToken").asText();
        call(delete("/api/notifications/" + id), other).andExpect(status().isNotFound());
        call(get("/api/notifications"), token).andExpect(jsonPath("$.unread").value(1));
        call(delete("/api/notifications/" + id), token).andExpect(status().isNoContent());
        call(get("/api/notifications"), token).andExpect(jsonPath("$.unread").value(0)).andExpect(jsonPath("$.items.length()").value(0));
        call(delete("/api/notifications/" + id), token).andExpect(status().isNotFound());
    }

    @Test void acceptedActivityPreventsDailyReminder() throws Exception {
        var event=input("reminder-accepted","ACCEPTED");event.put("submittedAt","2025-01-03T17:00:00Z");
        submit(event,token).andExpect(status().isCreated());
        var settings=Map.of("remindersEnabled",true,"reminderTime","18:00","streakAlertEnabled",true,"streakAlertTime","20:00","goalReminderEnabled",false,"timezone","UTC");
        call(put("/api/reminder-settings").contentType("application/json").content(json.writeValueAsBytes(settings)),token).andExpect(status().isOk());
        long id=db.queryForObject("select id from reminder_settings where user_id=?",Long.class,user);
        reminders.process(id,java.time.Instant.parse("2025-01-03T20:05:00Z"));
        call(get("/api/notifications"),token).andExpect(jsonPath("$.unread").value(0));
    }

    @Test void timezoneChangesRebuildActivityFromSubmissionsInBothSettingsPages() throws Exception {
        var accepted=input("zone-accepted","ACCEPTED");accepted.put("submittedAt","2025-01-01T23:30:00Z");
        submit(accepted,token).andExpect(status().isCreated());
        var failed=input("zone-failed","WRONG_ANSWER");failed.put("submittedAt","2025-01-01T23:31:00Z");
        submit(failed,token).andExpect(status().isCreated());
        var settings=Map.of("remindersEnabled",false,"reminderTime","18:00","streakAlertEnabled",false,"streakAlertTime","20:00","goalReminderEnabled",false,"timezone","Asia/Kolkata");
        call(put("/api/reminder-settings").contentType("application/json").content(json.writeValueAsBytes(settings)),token).andExpect(status().isOk());
        assertThat(count("select count(*) from daily_activities where activity_date='2025-01-01' and user_id=?")).isZero();
        assertThat(count("select accepted_count from daily_activities where activity_date='2025-01-02' and user_id=?")).isEqualTo(1);
        assertThat(count("select attempted_count from daily_activities where activity_date='2025-01-02' and user_id=?")).isEqualTo(1);
        var profile=body(call(get("/api/users/me"),token));
        var update=new HashMap<String,Object>();
        for(String field:List.of("fullName","username","email")) update.put(field,profile.get(field).asText());
        update.put("timezone","UTC");
        call(put("/api/users/me").contentType("application/json").content(json.writeValueAsBytes(update)),token).andExpect(status().isOk());
        assertThat(count("select count(*) from daily_activities where activity_date='2025-01-02' and user_id=?")).isZero();
        assertThat(count("select accepted_count from daily_activities where activity_date='2025-01-01' and user_id=?")).isEqualTo(1);
        assertThat(count("select attempted_count from daily_activities where activity_date='2025-01-01' and user_id=?")).isEqualTo(1);
    }

    @Test void goalProgressCountsDistinctSolvesWithinGoalPeriod() throws Exception {
        var now=java.time.Instant.now();
        var a=input("goal-one","ACCEPTED");a.put("submittedAt",now.toString());submit(a,token).andExpect(status().isCreated());
        var b=input("goal-two","ACCEPTED");b.put("submittedAt",now.toString());submit(b,token).andExpect(status().isCreated());
        var goal=Map.of("goalType","DAILY","targetValue",2,"startDate",java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString());
        call(post("/api/goals").contentType("application/json").content(json.writeValueAsBytes(goal)),token)
            .andExpect(status().isCreated()).andExpect(jsonPath("$.currentValue").value(1)).andExpect(jsonPath("$.percent").value(50));
    }

    @Test void goalsCountPreviouslySolvedProblemsAcceptedAgainDuringThePeriod() throws Exception {
        var earlier=input("goal-earlier","ACCEPTED");earlier.put("submittedAt",java.time.Instant.now().minusSeconds(86400 * 14).toString());
        submit(earlier,token).andExpect(status().isCreated());
        var current=input("goal-current","ACCEPTED");current.put("submittedAt",java.time.Instant.now().toString());
        submit(current,token).andExpect(status().isCreated());
        var repeated=input("goal-repeat","ACCEPTED");repeated.put("submittedAt",java.time.Instant.now().toString());
        submit(repeated,token).andExpect(status().isCreated());
        var failed=input("goal-failed","WRONG_ANSWER");failed.put("platformProblemId",key+"-failed");failed.put("submittedAt",java.time.Instant.now().toString());
        submit(failed,token).andExpect(status().isCreated());
        for (String type : List.of("DAILY", "WEEKLY")) {
            var goal=Map.of("goalType",type,"targetValue",2);
            call(post("/api/goals").contentType("application/json").content(json.writeValueAsBytes(goal)),token)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.currentValue").value(1))
                .andExpect(jsonPath("$.percent").value(50));
        }
    }

    @Test void endedDailyAndWeeklyGoalsRetainFinalPeriodProgress() throws Exception {
        var today=java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        var past=today.minusDays(14);
        var event=input("past-goal","ACCEPTED");event.put("submittedAt",past.atTime(12,0).toInstant(java.time.ZoneOffset.UTC).toString());
        submit(event,token).andExpect(status().isCreated());
        for(String type:List.of("DAILY","WEEKLY")) {
            var completed=Map.of("goalType",type,"targetValue",1,"startDate",past.toString(),"endDate",past.toString());
            call(post("/api/goals").contentType("application/json").content(json.writeValueAsBytes(completed)),token)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.currentValue").value(1)).andExpect(jsonPath("$.status").value("COMPLETED"));
            var incomplete=Map.of("goalType",type,"targetValue",2,"startDate",past.toString(),"endDate",past.toString());
            call(post("/api/goals").contentType("application/json").content(json.writeValueAsBytes(incomplete)),token)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.currentValue").value(1)).andExpect(jsonPath("$.status").value("EXPIRED"));
        }
    }

}
