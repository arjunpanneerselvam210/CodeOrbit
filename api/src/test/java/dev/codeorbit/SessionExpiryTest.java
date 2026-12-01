package dev.codeorbit;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Transactional
class SessionExpiryTest extends PostgresTest {
  @Autowired JdbcClient db;
  @Autowired Accounts accounts;

  @Test
  void expiredExtensionAndParentSessionAreDenied() {
    var user =
        db.sql(
                "insert into member(username,password_hash,display_name,email,zone) values(?,"
                    + " 'unused','Test','test@example.test','UTC') returning id")
            .param(UUID.randomUUID().toString())
            .query(UUID.class)
            .single();
    var session =
        db.sql(
                "insert into web_session(owner,refresh_hash,expires) values(?,?,now()+interval '1"
                    + " hour') returning id")
            .params(user, UUID.randomUUID().toString())
            .query(UUID.class)
            .single();
    String token = UUID.randomUUID().toString();
    db.sql("insert into extension_grant values(?,?,now()-interval '1 second')")
        .params(SessionTokens.hash(token), session)
        .update();
    assertEquals(
        401,
        assertThrows(ResponseStatusException.class, () -> accounts.status("Bearer " + token))
            .getStatusCode()
            .value());
    db.sql("update extension_grant set expires=now()+interval '1 hour' where session_id=?")
        .param(session)
        .update();
    db.sql("update web_session set expires=now() where id=?").param(session).update();
    assertEquals(
        401,
        assertThrows(ResponseStatusException.class, () -> accounts.status("Bearer " + token))
            .getStatusCode()
            .value());
  }
}
