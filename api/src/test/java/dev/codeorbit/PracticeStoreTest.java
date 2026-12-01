package dev.codeorbit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class PracticeStoreTest extends PostgresTest {
  @Autowired PracticeStore store;
  @Autowired Accounts accounts;
  @Autowired JdbcClient db;
  @Autowired ProviderCatalog catalog;
  UUID owner, link;
  String problem = UUID.randomUUID().toString();
  Instant first = Instant.parse("2026-01-10T10:00:00Z");

  @BeforeEach
  void setup() {
    owner =
        db.sql(
                "insert into member(username,password_hash,display_name,email,zone)"
                    + " values(?,'unused','Test','test@example.test','UTC') returning id")
            .param(UUID.randomUUID().toString())
            .query(UUID.class)
            .single();
    link =
        db.sql(
                "insert into platform_link(owner,platform,handle) values(?,'codeforces','fixture')"
                    + " returning id")
            .param(owner)
            .query(UUID.class)
            .single();
  }

  @AfterEach
  void cleanup() {
    db.sql("delete from platform_snapshot where link_id=?").param(link).update();
    db.sql("delete from submission where owner=?").param(owner).update();
    db.sql("delete from user_solve where owner=?").param(owner).update();
    db.sql("delete from platform_link where id=?").param(link).update();
    db.sql("delete from member where id=?").param(owner).update();
    db.sql("delete from problem_topic where problem_id=?").param(problem).update();
    db.sql("delete from platform_problem where problem_id=?").param(problem).update();
  }

  PracticeProvider.Event event(String id, Instant at, boolean accepted) {
    return new PracticeProvider.Event(
        id,
        problem,
        "Two Sum",
        "900",
        List.of("Arrays", "Hash Tables"),
        "JavaScript",
        at,
        null,
        accepted);
  }

  PracticeProvider.Batch batch(Instant sampled, Integer total, PracticeProvider.Event... events) {
    return new PracticeProvider.Batch(
        sampled, "test fixture", "profile-wide summary", null, total, List.of(events));
  }

  SecurityConfiguration.Identity user() {
    return new SecurityConfiguration.Identity(owner, UUID.randomUUID());
  }

  @Test
  void concurrentReplayAndOverlappingSources() throws Exception {
    var early = event("a", first, true);
    store.observe(owner, link, event("b", first.plusSeconds(100), true));
    var gate = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(6)) {
      List<Future<?>> work = new ArrayList<>();
      for (int i = 0; i < 6; i++) {
        boolean provider = i % 2 == 0;
        work.add(
            pool.submit(
                () -> {
                  gate.await();
                  if (provider) store.save(owner, link, batch(first, 8, early));
                  else store.observe(owner, link, early);
                  return null;
                }));
      }
      gate.countDown();
      for (var future : work) future.get(20, TimeUnit.SECONDS);
    }
    store.observe(owner, link, event("rejected", first, false));
    store.observe(owner, link, event(null, first, true));
    store.save(owner, link, batch(first.minusSeconds(100), 4));
    store.save(owner, link, batch(first.plusSeconds(200), null));
    var result = accounts.links(user()).getFirst();
    assertEquals(8, result.get("reportedSolved"));
    assertEquals(1L, result.get("identifiedSolves"));
    assertEquals(2L, result.get("acceptedEvents"));
    assertEquals(
        1L,
        db.sql("select count(*) from user_solve where owner=? and first_at=?")
            .params(owner, java.sql.Timestamp.from(first))
            .query(Long.class)
            .single());
    assertEquals(
        2L,
        db.sql("select count(*) from problem_topic where problem_id=?")
            .param(problem)
            .query(Long.class)
            .single());
    assertTrue(
        db.sql(
                "select provider_verified and extension_observed from submission where link_id=?"
                    + " and submission_id='a'")
            .param(link)
            .query(Boolean.class)
            .single());
  }

  @Test
  void outagePreservesSnapshotAndDateOnlyEvidence() throws Exception {
    var day = LocalDate.of(2026, 3, 5);
    var e =
        new PracticeProvider.Event(
            "date-only", problem, "Problem", null, List.of(), "Java", null, day, true);
    store.save(owner, link, batch(first, null, e));
    var adapter = mock(CodeforcesProvider.class);
    when(adapter.platform()).thenReturn("codeforces");
    when(adapter.capabilities()).thenReturn(Set.of("recentAccepted"));
    when(adapter.fetch("fixture")).thenThrow(new IOException("offline"));
    var sync = new PracticeSync(store, new ProviderCatalog(adapter));
    var before = accounts.links(user()).getFirst();
    assertEquals(
        502,
        assertThrows(ResponseStatusException.class, () -> sync.sync(user(), link))
            .getStatusCode()
            .value());
    var after = accounts.links(user()).getFirst();
    assertEquals(before.get("lastSuccess"), after.get("lastSuccess"));
    assertEquals(true, after.get("syncFailed"));
    assertEquals(1L, after.get("acceptedEvents"));
    assertTrue(
        db.sql("select occurred_at is null and provider_date=? from submission where link_id=?")
            .params(day, link)
            .query(Boolean.class)
            .single());
    assertEquals(
        429,
        assertThrows(ResponseStatusException.class, () -> sync.sync(user(), link))
            .getStatusCode()
            .value());
    assertTrue(catalog.get("leetcode").capabilities().isEmpty());
    assertTrue(catalog.get("geeksforgeeks").capabilities().isEmpty());
  }
}
