package dev.codeorbit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
class ExtensionObservationTest extends PostgresTest {
  @Autowired JdbcClient db;
  @Autowired ExtensionObservations extension;
  @MockitoBean CodeforcesProvider provider;

  @Test
  void requiresLiveScopedGrantAndProviderProof() throws Exception {
    var owner =
        db.sql(
                "insert into member(username,password_hash,display_name,email,zone)"
                    + " values(?,'test','test','a@example.test','UTC') returning id")
            .param(UUID.randomUUID().toString())
            .query(UUID.class)
            .single();
    var session =
        db.sql(
                "insert into web_session(owner,refresh_hash,expires) values(?,?,now()+interval '1"
                    + " hour') returning id")
            .params(owner, UUID.randomUUID().toString())
            .query(UUID.class)
            .single();
    var link =
        db.sql(
                "insert into platform_link(owner,platform,handle) values(?,'codeforces','alice')"
                    + " returning id")
            .param(owner)
            .query(UUID.class)
            .single();
    String token = "A".repeat(43), bearer = "Bearer " + token;
    db.sql("insert into extension_grant values(?,?,now()+interval '5 minutes',null)")
        .params(SessionTokens.hash(token), session)
        .update();
    var candidate = new ExtensionObservations.Candidate(link, "Alice", 100, 123);
    assertEquals(
        403,
        assertThrows(ResponseStatusException.class, () -> extension.observe(bearer, candidate))
            .getStatusCode()
            .value());
    db.sql("update extension_grant set capture_link=? where session_id=?")
        .params(link, session)
        .update();
    assertEquals(
        403,
        assertThrows(
                ResponseStatusException.class,
                () ->
                    extension.observe(
                        bearer, new ExtensionObservations.Candidate(link, "bob", 100, 123)))
            .getStatusCode()
            .value());
    verifyNoInteractionsOnLookup();
    when(provider.submission("alice", 100, 123)).thenReturn(Optional.empty());
    assertEquals("unverified", extension.observe(bearer, candidate).get("status"));
    assertEquals(0, extension.overview(bearer).submissions());
    var event =
        new PracticeProvider.Event(
            "123",
            "100/A",
            "Fixture",
            "900",
            List.of("math"),
            "JavaScript",
            Instant.now(),
            null,
            true);
    when(provider.submission("alice", 100, 123)).thenReturn(Optional.of(event));
    extension.observe(bearer, candidate);
    extension.observe(bearer, candidate);
    assertEquals(1, extension.overview(bearer).solves());
    assertEquals(1, extension.overview(bearer).submissions());
    assertTrue(
        db.sql("select provider_verified and extension_observed from submission where link_id=?")
            .param(link)
            .query(Boolean.class)
            .single());
    db.sql("update platform_link set active=false where id=?").param(link).update();
    assertEquals(
        403,
        assertThrows(ResponseStatusException.class, () -> extension.observe(bearer, candidate))
            .getStatusCode()
            .value());
    db.sql("delete from web_session where id=?").param(session).update();
    assertEquals(
        401,
        assertThrows(ResponseStatusException.class, () -> extension.overview(bearer))
            .getStatusCode()
            .value());
  }

  private void verifyNoInteractionsOnLookup() throws Exception {
    verify(provider, never()).submission(anyString(), anyLong(), anyLong());
  }
}
