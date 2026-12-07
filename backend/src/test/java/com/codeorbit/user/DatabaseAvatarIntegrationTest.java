package com.codeorbit.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="app.avatar-storage=database") @AutoConfigureMockMvc
class DatabaseAvatarIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;

    @Test void avatarSurvivesWithoutFilesystemAndCanBeReplaced() throws Exception {
        db.execute("create table if not exists avatar_blobs (user_id bigint primary key, image_data bytea not null)");
        String name="a"+UUID.randomUUID().toString().replace("-", "").substring(0,12);
        var fields=Map.of("fullName",name,"username",name,"email",name+"@example.test","password","test-password","confirmPassword","test-password");
        var response=mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsBytes(fields))).andExpect(status().isCreated()).andReturn();
        String token=json.readTree(response.getResponse().getContentAsByteArray()).path("accessToken").asText();
        byte[] png=Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=");
        var file=new MockMultipartFile("file","avatar.png","image/png",png);
        mvc.perform(multipart("/api/users/me/avatar").file(file).header("Authorization","Bearer "+token)).andExpect(status().isOk());
        byte[] retrieved=mvc.perform(get("/api/users/"+name+"/avatar")).andExpect(status().isOk()).andExpect(content().contentType("image/png")).andReturn().getResponse().getContentAsByteArray();
        assertThat(retrieved).isEqualTo(png);
        mvc.perform(multipart("/api/users/me/avatar").file(file).header("Authorization","Bearer "+token)).andExpect(status().isOk());
        assertThat(db.queryForObject("select count(*) from avatar_blobs",Integer.class)).isEqualTo(1);
    }
}
