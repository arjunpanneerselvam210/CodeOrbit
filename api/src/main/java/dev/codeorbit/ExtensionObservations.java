package dev.codeorbit;

import java.io.IOException;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/extension")
class ExtensionObservations {
  record Grant(UUID owner, UUID link, String handle) {}

  record Candidate(UUID link, String handle, long contest, long submission) {}

  record Overview(UUID link, String handle, Long solves, Long submissions) {}

  private final JdbcClient db;
  private final PracticeStore store;
  private final CodeforcesProvider provider;
  private final TransactionTemplate tx;

  ExtensionObservations(
      JdbcClient db, PracticeStore store, CodeforcesProvider provider, TransactionTemplate tx) {
    this.db = db;
    this.store = store;
    this.provider = provider;
    this.tx = tx;
  }

  private Grant grant(String bearer, boolean lock) {
    if (!bearer.matches("Bearer [A-Za-z0-9_-]{43}"))
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    return db.sql(
            """
            select s.owner,l.id,l.handle from extension_grant g join web_session s on s.id=g.session_id
            left join platform_link l on l.id=g.capture_link and l.owner=s.owner and l.active and l.platform='codeforces'
            where g.token_hash=? and least(g.expires,s.expires)>clock_timestamp()
            """
                + (lock ? " for share of g,s" : ""))
        .param(SessionTokens.hash(bearer.substring(7)))
        .query(
            (r, i) ->
                new Grant(r.getObject(1, UUID.class), r.getObject(2, UUID.class), r.getString(3)))
        .optional()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
  }

  @GetMapping("/overview")
  Overview overview(@RequestHeader(value = "Authorization", defaultValue = "") String bearer) {
    var g = grant(bearer, false);
    if (g.link == null) return new Overview(null, null, null, null);
    return db.sql(
            """
            select (select count(*) from user_solve where owner=?) solves,
            (select count(*) from submission where owner=?) submissions
            """)
        .params(g.owner, g.owner)
        .query((r, i) -> new Overview(g.link, g.handle, r.getLong(1), r.getLong(2)))
        .single();
  }

  private Grant bound(String bearer, Candidate c, boolean lock) {
    var g = grant(bearer, lock);
    if (g.link == null || !g.link.equals(c.link) || !g.handle.equalsIgnoreCase(c.handle))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    return g;
  }

  @PostMapping("/observations")
  Map<String, String> observe(
      @RequestHeader(value = "Authorization", defaultValue = "") String bearer,
      @RequestBody Candidate candidate) {
    if (candidate.contest <= 0
        || candidate.submission <= 0
        || candidate.handle == null
        || !candidate.handle.matches("[A-Za-z0-9_.-]{1,100}"))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    var g = bound(bearer, candidate, false);
    try {
      var event = provider.submission(g.handle, candidate.contest, candidate.submission);
      if (event.isEmpty()) return Map.of("status", "unverified");
      tx.executeWithoutResult(
          t -> {
            var current = bound(bearer, candidate, true);
            store.verifiedObservation(current.owner, current.link, event.get());
          });
      return Map.of("status", "recorded");
    } catch (IOException | tools.jackson.core.JacksonException ex) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    }
  }
}
