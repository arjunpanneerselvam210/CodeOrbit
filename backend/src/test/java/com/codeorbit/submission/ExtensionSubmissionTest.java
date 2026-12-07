package com.codeorbit.submission;

import com.codeorbit.platform.Platform;
import com.codeorbit.platform.PlatformAccount;
import com.codeorbit.platform.PlatformRepository;
import com.codeorbit.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="app.extension-origin=chrome-extension://jphbmgkgcbpdicdhpnkjkhibepapogge")
@AutoConfigureMockMvc
class ExtensionSubmissionTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired jakarta.persistence.EntityManager db;
    @Autowired org.springframework.transaction.support.TransactionTemplate tx;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test void corsAllowsOnlyConfiguredExtensionOrigin() throws Exception {
        mvc.perform(options("/api/submissions")
                .header("Origin","chrome-extension://jphbmgkgcbpdicdhpnkjkhibepapogge")
                .header("Access-Control-Request-Method","POST")
                .header("Access-Control-Request-Headers","authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin","chrome-extension://jphbmgkgcbpdicdhpnkjkhibepapogge"));
        mvc.perform(options("/api/submissions")
                .header("Origin","chrome-extension://aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa")
                .header("Access-Control-Request-Method","POST"))
                .andExpect(status().isForbidden());
    }

    @Test void importedMetadataCanReceiveSourceOnceWithoutChangingCounters() throws Exception {
        String name="x"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        var register=Map.of("fullName",name,"username",name,"email",name+"@example.com","password","testing-pass-123","confirmPassword","testing-pass-123");
        var response=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(register)))
                .andExpect(status().isCreated()).andReturn();
        var session=json.readTree(response.getResponse().getContentAsByteArray());
        String token=session.path("accessToken").asText();long user=session.path("user").path("id").asLong();
        com.codeorbit.TestPlatforms.connect(jdbc,user,Platform.CODEFORCES);
        tx.executeWithoutResult(status -> {
            db.createNativeQuery("insert into problems (platform,platform_problem_id,title,problem_url) values ('CODEFORCES','4A','Watermelon','https://codeforces.com/contest/4/problem/A') on conflict do nothing").executeUpdate();
            db.createNativeQuery("insert into submissions (user_id,problem_id,platform,external_submission_id,language,status,submitted_at,created_at) select :u,id,'CODEFORCES','1234','Java','ACCEPTED',current_timestamp,current_timestamp from problems where platform='CODEFORCES' and platform_problem_id='4A'").setParameter("u",user).executeUpdate();
        });
        var fields=new HashMap<String,Object>();fields.put("platform","CODEFORCES");fields.put("platformProblemId","4A");
        fields.put("title","Watermelon");fields.put("problemUrl","https://codeforces.com/contest/4/problem/A");
        fields.put("language","Java");fields.put("status","ACCEPTED");fields.put("sourceCode","class A {}");
        fields.put("externalSubmissionId","1234");fields.put("skipAutoSync",true);
        var first=mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(fields)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(true)).andExpect(jsonPath("$.sync").isEmpty()).andReturn();
        mvc.perform(post("/api/submissions").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(fields)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.duplicate").value(true));
        long id=json.readTree(first.getResponse().getContentAsByteArray()).at("/submission/id").asLong();
        mvc.perform(get("/api/submissions/"+id).header("Authorization","Bearer "+token))
                .andExpect(jsonPath("$.sourceCode").value("class A {}"));
        mvc.perform(get("/api/submissions").header("Authorization","Bearer "+token)).andExpect(jsonPath("$.totalItems").value(1));
    }
}
