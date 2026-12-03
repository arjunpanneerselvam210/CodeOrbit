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
        var data=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","secret123","confirmPassword","secret123");
        return body(mvc.perform(post("/api/auth/register").contentType("application/json")
                .content(json.writeValueAsBytes(data))).andExpect(status().isCreated()));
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
}
