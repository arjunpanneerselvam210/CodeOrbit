package dev.codeorbit;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.*;

@SpringBootTest(
    properties = {
      "CODEORBIT_ARCHIVE_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
      "codeorbit.archive.poll-ms=3600000"
    })
@Import(ArchiveIntegrationTest.Fixtures.class)
class ArchiveIntegrationTest extends PostgresTest {
  @TestConfiguration
  static class Fixtures {
    @Bean
    @Primary
    TestGitHub remote(Environment env, ObjectMapper json) {
      return new TestGitHub(env, json);
    }

    @Bean
    AcceptedSourceProvider fixtureSource() {
      return new AcceptedSourceProvider() {
        public String platform() {
          return "codeforces";
        }

        public byte[] acceptedSource(
            UUID owner,
            UUID link,
            String handle,
            String submission,
            String problem,
            String language) {
          return ("// accepted " + submission).getBytes(StandardCharsets.UTF_8);
        }
      };
    }
  }

  static class TestGitHub extends GitHub {
    final Map<String, Map<?, ?>> files = new HashMap<>();
    final ObjectMapper json;
    int writes, deny;
    boolean revoked;

    TestGitHub(Environment env, ObjectMapper json) {
      super(env, json);
      this.json = json;
    }

    boolean enabled() {
      return true;
    }

    final java.security.KeyPair signingKey = keyPair();

    static java.security.KeyPair keyPair() {
      try {
        return java.security.KeyPairGenerator.getInstance("RSA").generateKeyPair();
      } catch (java.security.GeneralSecurityException e) {
        throw new AssertionError(e);
      }
    }

    String config(String key) {
      return key.equals("PRIVATE_KEY")
          ? Base64.getEncoder().encodeToString(signingKey.getPrivate().getEncoded())
          : "fixture";
    }

    JsonNode request(String url, String token, String method, Object body) {
      Object response;
      if (url.endsWith("/app/installations/1/access_tokens")) {
        if (revoked) throw new Failure(404, 0);
        try {
          var jwt = com.nimbusds.jwt.SignedJWT.parse(token);
          assertTrue(
              jwt.verify(
                  new com.nimbusds.jose.crypto.RSASSAVerifier(
                      (java.security.interfaces.RSAPublicKey) signingKey.getPublic())));
        } catch (Exception e) {
          throw new AssertionError(e);
        }
        var scope = (Map<?, ?>) body;
        assertEquals(Map.of("contents", "write"), scope.get("permissions"));
        assertTrue(List.of(List.of(17L), List.of(18L)).contains(scope.get("repository_ids")));
        response = Map.of("permissions", Map.of("contents", "write"), "token", "installation");
      } else if (url.contains("/oauth/access_token"))
        response = Map.of("access_token", "user-token");
      else if (url.endsWith("/user")) response = Map.of("id", 7, "login", "test");
      else if (url.contains("/user/installations/1/repositories"))
        response =
            Map.of(
                "repositories",
                List.of(
                    Map.of("id", 17, "full_name", "test/archive", "visibility", "private"),
                    Map.of("id", 18, "full_name", "test/next", "visibility", "private")));
      else if (url.contains("/branches/")) response = Map.of("name", "main");
      else if (url.contains("/commits?")) {
        String path = java.net.URLDecoder.decode(url.split("&path=")[1], StandardCharsets.UTF_8);
        response =
            List.of(
                Map.of(
                    "sha",
                    "a".repeat(40),
                    "commit",
                    Map.of("message", files.get(path).get("message"))));
      } else if (url.contains("/contents/")) {
        assertEquals("installation", token);
        String path = url.split("/contents/")[1].split("[?]")[0];
        if (method.equals("PUT")) {
          if (deny != 0) throw new Failure(deny, 60);
          assertFalse(files.containsKey(path));
          files.put(path, (Map<?, ?>) body);
          writes++;
          response = Map.of("commit", Map.of("sha", "a".repeat(40)));
        } else {
          if (!files.containsKey(path)) throw new Failure(404, 0);
          response = Map.of("type", "file", "content", files.get(path).get("content"));
        }
      } else if (url.endsWith("/repos/test/archive") || url.endsWith("/repos/test/next")) {
        response =
            Map.of("id", url.endsWith("/next") ? 18 : 17, "permissions", Map.of("push", true));
      } else throw new AssertionError(url);
      return json.valueToTree(response);
    }
  }

  @Autowired Accounts accounts;
  @Autowired ExtensionArchives extension;
  @Autowired Archives archives;
  @Autowired PracticeStore store;
  @Autowired GitHubController controller;
  @Autowired JdbcClient db;
  @Autowired TransactionTemplate tx;
  @Autowired TestGitHub remote;

  @Test
  void archiveLifecycle() {
    UUID owner =
        db.sql(
                "insert into member(username,password_hash,display_name,email,zone)"
                    + " values(?,'x','Test','t@example.test','UTC') returning id")
            .param(UUID.randomUUID().toString())
            .query(UUID.class)
            .single();
    UUID link =
        db.sql(
                "insert into platform_link(owner,platform,handle) values(?,'codeforces','tester')"
                    + " returning id")
            .param(owner)
            .query(UUID.class)
            .single();
    UUID session =
        db.sql(
                "insert into web_session(owner,refresh_hash,expires) values(?,?,now()+interval '1"
                    + " day') returning id")
            .params(owner, UUID.randomUUID().toString())
            .query(UUID.class)
            .single();
    var user = new SecurityConfiguration.Identity(owner, session);
    String problem = UUID.randomUUID().toString();
    try {
      String url = controller.start(user).get("url");
      assertTrue(url.contains("code_challenge_method=S256"));
      var callback =
          new GitHubController.Callback(url.split("&state=")[1].split("&")[0], "oauth-code");
      assertThrows(
          ResponseStatusException.class,
          () ->
              controller.callback(
                  new SecurityConfiguration.Identity(owner, UUID.randomUUID()), callback));
      controller.callback(user, callback);
      assertThrows(ResponseStatusException.class, () -> controller.callback(user, callback));
      UUID version =
          db.sql("select version from github_connection where owner=?")
              .param(owner)
              .query(UUID.class)
              .single();
      controller.bind(
          user,
          new GitHubController.Target(version, 1, 17, "test/archive", "private", "main", true));
      UUID binding = archives.binding(owner).version();
      for (String id : List.of("one", "two", "three", "four", "five", "six", "seven", "eight")) {
        store.verifiedObservation(
            owner,
            link,
            new PracticeProvider.Event(
                id, problem, "Two Sum", null, List.of(), "JavaScript", Instant.now(), null, true));
      }
      var one = selection(owner, link, binding, "one", "HashMap");
      String limited = pair(user, link, null);
      assertTrue(extension.options(limited).submissions().isEmpty());
      assertThrows(ResponseStatusException.class, () -> extension.save(limited, one));
      String permitted = pair(user, link, binding);
      assertTrue(extension.options(permitted).submissions().contains("one"));
      assertEquals(one.path(), extension.preview(permitted, one).path());
      var receipt = extension.save(permitted, one);
      assertEquals("pending", receipt.get("state"));
      UUID first = (UUID) receipt.get("job");
      assertEquals(first, archives.save(owner, one));
      var two = selection(owner, link, binding, "two", "HashMap");
      assertTrue(two.path().endsWith("/HashMap-2.js"));
      UUID second = archives.save(owner, two);
      assertFalse(
          Arrays.equals(
              "// accepted one".getBytes(),
              db.sql("select source from archive_job where id=?")
                  .param(first)
                  .query((r, i) -> r.getBytes(1))
                  .single()));
      tx.executeWithoutResult(
          status -> {
            assertTrue(archives.deliverOne());
            status.setRollbackOnly();
          });
      assertEquals(1, remote.writes);
      assertTrue(archives.deliverOne());
      assertTrue(archives.deliverOne());
      assertEquals(2, remote.writes);
      assertEquals(
          1,
          db.sql("select count(*) from user_solve where owner=?")
              .param(owner)
              .query(Integer.class)
              .single());
      for (UUID id : List.of(first, second)) {
        assertTrue(
            db.sql(
                    "select state='synced' and source is null and commit_sha=? from archive_job"
                        + " where id=?")
                .params("a".repeat(40), id)
                .query(Boolean.class)
                .single());
      }
      var occupied = selection(owner, link, binding, "three", "Occupied");
      remote.files.put(
          occupied.path(),
          Map.of(
              "content",
              Base64.getEncoder().encodeToString("// accepted three".getBytes()),
              "message",
              "unrelated"));
      UUID third = archives.save(owner, occupied);
      archives.deliverOne();
      assertState(third, "failed");
      remote.revoked = true;
      UUID fourth = archives.save(owner, selection(owner, link, binding, "four", "Revoked"));
      archives.deliverOne();
      assertState(fourth, "failed");
      remote.revoked = false;
      remote.deny = 422;
      UUID fifth = archives.save(owner, selection(owner, link, binding, "five", "Protected"));
      archives.deliverOne();
      assertState(fifth, "failed");
      remote.deny = 429;
      UUID sixth = archives.save(owner, selection(owner, link, binding, "six", "Rate limited"));
      for (int i = 0; i < 5; i++) {
        archives.deliverOne();
        if (i < 4)
          assertEquals(
              1,
              db.sql(
                      "update archive_job set available_at=now() where id=? and"
                          + " available_at>now()+interval '55 seconds' and state='pending'")
                  .param(sixth)
                  .update());
      }
      assertState(sixth, "failed");
      remote.deny = 0;
      UUID seventh = archives.save(owner, selection(owner, link, binding, "seven", "Switch"));
      controller.bind(
          user, new GitHubController.Target(binding, 1, 18, "test/next", "private", "main", true));
      assertState(seventh, "disconnected");
      assertThrows(ResponseStatusException.class, () -> extension.save(permitted, one));
      assertThrows(ResponseStatusException.class, () -> archives.save(owner, one));
      UUID eighth =
          archives.save(
              owner,
              selection(owner, link, archives.binding(owner).version(), "eight", "Disconnect"));
      controller.disconnect(user);
      assertState(eighth, "disconnected");
      assertEquals(2, remote.writes);
      for (String bad : List.of("", "../file", "CON", "a/b"))
        assertThrows(ResponseStatusException.class, () -> Archives.segment(bad));
      assertThrows(ResponseStatusException.class, () -> Archives.extension("unknown"));
    } finally {
      for (String table :
          List.of(
              "archive_job",
              "github_connection",
              "web_session",
              "submission",
              "user_solve",
              "platform_link"))
        db.sql("delete from " + table + " where owner=?").param(owner).update();
      db.sql("delete from member where id=?").param(owner).update();
      db.sql("delete from platform_problem where problem_id=?").param(problem).update();
    }
  }

  String pair(SecurityConfiguration.Identity user, UUID link, UUID binding) {
    var code = accounts.pair();
    accounts.approve(user, new Accounts.Code(code.get("code"), link, binding));
    return "Bearer " + accounts.exchange(new Accounts.Exchange(code.get("secret"))).get("token");
  }

  Archives.Selection selection(UUID owner, UUID link, UUID binding, String id, String name) {
    String path =
        archives.preview(owner, new Archives.Selection(link, id, name, binding, null)).path();
    return new Archives.Selection(link, id, name, binding, path);
  }

  void assertState(UUID job, String state) {
    assertTrue(
        db.sql("select state=? and source is null from archive_job where id=?")
            .params(state, job)
            .query(Boolean.class)
            .single());
  }
}
