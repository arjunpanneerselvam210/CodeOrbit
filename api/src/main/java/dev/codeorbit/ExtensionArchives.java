package dev.codeorbit;

import static dev.codeorbit.Archives.fail;

import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@Transactional
@RequestMapping("/api/extension/archive")
class ExtensionArchives {
  record Grant(UUID owner, UUID link, UUID binding, String platform) {}

  record Options(UUID link, UUID binding, List<String> submissions) {}

  private final JdbcClient db;
  private final Archives archives;

  ExtensionArchives(JdbcClient db, Archives archives) {
    this.db = db;
    this.archives = archives;
  }

  private Grant grant(String bearer) {
    if (!bearer.matches("Bearer [A-Za-z0-9_-]{43}"))
      throw fail(HttpStatus.UNAUTHORIZED, "Pair the extension");
    return db.sql(
            """
select s.owner,l.id,g.archive_binding,l.platform from extension_grant g join web_session s on s.id=g.session_id
join platform_link l on l.id=g.capture_link and l.owner=s.owner and l.active
join github_connection c on c.owner=s.owner and c.version=g.archive_binding and c.repository is not null
where g.token_hash=? and least(s.expires,g.expires)>clock_timestamp()
""")
        .param(SessionTokens.hash(bearer.substring(7)))
        .query(
            (r, i) ->
                new Grant(
                    r.getObject(1, UUID.class),
                    r.getObject(2, UUID.class),
                    r.getObject(3, UUID.class),
                    r.getString(4)))
        .optional()
        .orElse(null);
  }

  @GetMapping("/options")
  Options options(@RequestHeader(value = "Authorization", defaultValue = "") String token) {
    var g = grant(token);
    if (g == null || !archives.sourcePlatforms().contains(g.platform))
      return new Options(null, null, List.of());
    var ids =
        db.sql(
                "select submission_id from submission where owner=? and link_id=? and"
                    + " provider_verified and extension_observed order by occurred_at desc nulls"
                    + " last limit 25")
            .params(g.owner, g.link)
            .query(String.class)
            .list();
    return new Options(g.link, g.binding, ids);
  }

  private Grant check(String bearer, Archives.Selection s) {
    var g = grant(bearer);
    if (g == null || !g.link.equals(s.link()) || !g.binding.equals(s.binding()))
      throw fail(HttpStatus.FORBIDDEN, "Archive permission unavailable");
    archives.lock(g.owner);
    // Revocation and disconnect serialize with this local Save transaction.
    if (db.sql(
            "select g.token_hash from extension_grant g join web_session w on w.id=g.session_id"
                + " where g.token_hash=? and least(w.expires,g.expires)>now() for share of g,w")
        .param(SessionTokens.hash(bearer.substring(7)))
        .query(String.class)
        .optional()
        .isEmpty()) throw fail(HttpStatus.UNAUTHORIZED, "Pair again");
    return g;
  }

  @PostMapping("/preview")
  Archives.Preview preview(
      @RequestHeader(value = "Authorization", defaultValue = "") String token,
      @RequestBody Archives.Selection s) {
    return archives.preview(check(token, s).owner, s);
  }

  @PostMapping("/save")
  @ResponseStatus(HttpStatus.ACCEPTED)
  Map<String, Object> save(
      @RequestHeader(value = "Authorization", defaultValue = "") String token,
      @RequestBody Archives.Selection s) {
    var owner = check(token, s).owner;
    var job = archives.save(owner, s);
    return Map.of("job", job, "state", archives.state(owner, job));
  }
}
