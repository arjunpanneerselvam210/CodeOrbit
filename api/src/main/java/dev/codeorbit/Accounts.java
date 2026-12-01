package dev.codeorbit;

import static dev.codeorbit.SecurityConfiguration.Identity;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Transactional
class Accounts {
  final JdbcClient db;
  final SessionTokens tokens;
  private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(12);
  private final String dummy = passwords.encode(UUID.randomUUID().toString());
  private final MemberRepository members;

  Accounts(JdbcClient db, SessionTokens tokens, MemberRepository members) {
    this.db = db;
    this.tokens = tokens;
    this.members = members;
  }

  record Profile(
      String username,
      String displayName,
      String email,
      String zone,
      Integer age,
      String contact) {}

  record Registration(Profile profile, String password) {}

  record Login(String username, String password) {}

  record Link(String platform, String handle) {}

  record Code(String code, UUID captureLink, UUID archiveBinding) {}

  record Exchange(String secret) {}

  static ResponseStatusException failure(HttpStatus status) {
    return new ResponseStatusException(status);
  }

  static String field(String s, int max) {
    if (s == null || s.isBlank() || s.length() > max) throw failure(HttpStatus.BAD_REQUEST);
    return s.strip();
  }

  String username(String name) {
    String clean = field(name, 32);
    if (!clean.matches("[A-Za-z0-9_]{3,32}")) throw failure(HttpStatus.BAD_REQUEST);
    return clean.toLowerCase(Locale.ROOT);
  }

  Profile checked(Profile p) {
    if (p == null) throw failure(HttpStatus.BAD_REQUEST);
    String email = field(p.email, 254);
    if (!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
        || (p.age != null && (p.age < 1 || p.age > 130))
        || !ZoneId.getAvailableZoneIds().contains(field(p.zone, 100)))
      throw failure(HttpStatus.BAD_REQUEST);
    return new Profile(
        username(p.username),
        field(p.displayName, 100),
        email,
        p.zone.strip(),
        p.age,
        p.contact == null || p.contact.isBlank() ? null : field(p.contact, 150));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  void conflict() {}

  @PostMapping("/api/auth/register")
  void register(@RequestBody Registration input) {
    Profile p = checked(input.profile);
    if (input.password == null
        || input.password.length() < 12
        || input.password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw failure(HttpStatus.BAD_REQUEST);
    var member = new Member();
    member.update(p);
    member.passwordHash = passwords.encode(input.password);
    members.saveAndFlush(member);
  }

  static void cookie(HttpServletResponse res, String name, String value, long seconds) {
    res.addHeader(
        "Set-Cookie",
        ResponseCookie.from(name, value)
            .httpOnly(true)
            .secure(true)
            .sameSite("Strict")
            .path("/")
            .maxAge(seconds)
            .build()
            .toString());
  }

  void credentials(HttpServletResponse res, UUID id, String refresh) {
    cookie(res, "__Host-access", tokens.issue(id), 600);
    cookie(res, "__Host-refresh", refresh, 604800);
  }

  @PostMapping("/api/auth/login")
  void login(@RequestBody Login input, HttpServletResponse res) {
    var user =
        db
            .sql("select id,password_hash from member where username=?")
            .param(username(input.username))
            .query()
            .listOfRows()
            .stream()
            .findFirst();
    if (input.password == null
        || input.password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
        || !passwords.matches(
            input.password, user.map(u -> u.get("password_hash").toString()).orElse(dummy))
        || user.isEmpty()) throw failure(HttpStatus.UNAUTHORIZED);
    String refresh = tokens.randomToken(32);
    var id =
        db.sql(
                "insert into web_session(owner,refresh_hash,expires) values(?,?,now()+interval '7"
                    + " days') returning id")
            .params(user.get().get("id"), SessionTokens.hash(refresh))
            .query(UUID.class)
            .single();
    credentials(res, id, refresh);
  }

  @PostMapping("/api/auth/refresh")
  void refresh(HttpServletRequest req, HttpServletResponse res) {
    String next = tokens.randomToken(32);
    var id =
        db.sql(
                "update web_session set refresh_hash=? where refresh_hash=? and expires>now()"
                    + " returning id")
            .params(
                SessionTokens.hash(next),
                SessionTokens.hash(SecurityConfiguration.cookie(req, "__Host-refresh")))
            .query(UUID.class)
            .optional()
            .orElseThrow(() -> failure(HttpStatus.UNAUTHORIZED));
    credentials(res, id, next);
  }

  @PostMapping("/api/auth/logout")
  void logout(
      @AuthenticationPrincipal Object principal, HttpServletRequest req, HttpServletResponse res) {
    if (principal instanceof Identity user)
      db.sql("delete from web_session where id=?").param(user.session()).update();
    db.sql("delete from web_session where refresh_hash=?")
        .param(SessionTokens.hash(SecurityConfiguration.cookie(req, "__Host-refresh")))
        .update();
    cookie(res, "__Host-access", "", 0);
    cookie(res, "__Host-refresh", "", 0);
  }

  @GetMapping("/api/account")
  Profile account(@AuthenticationPrincipal Identity u) {
    return members.findById(u.owner()).orElseThrow().profile();
  }

  @PutMapping("/api/account")
  void update(@AuthenticationPrincipal Identity u, @RequestBody Profile input) {
    var member = members.findById(u.owner()).orElseThrow();
    member.update(checked(input));
    members.saveAndFlush(member);
  }

  @GetMapping("/api/account/links")
  List<Map<String, Object>> links(@AuthenticationPrincipal Identity u) {
    return db.sql(
            """
select l.id,l.platform,l.handle,c.availability,l.sync_failed as "syncFailed",
  s.sampled_at as "lastSuccess",s.source,s.coverage,s.rating,a.reported_solved as "reportedSolved", a.sampled_at as "reportedAt",
  observed.solved as "identifiedSolves",observed.events as "acceptedEvents"
from platform_link l join platform_capability c on c.slug=l.platform
left join lateral (select * from platform_snapshot where link_id=l.id order by sampled_at desc limit 1) s on true
left join lateral (select reported_solved,sampled_at from platform_snapshot where link_id=l.id and reported_solved is not null order by sampled_at desc limit 1) a on true
cross join lateral (select count(distinct problem_id) solved,count(*) events from submission where link_id=l.id) observed
where l.owner=? and l.active order by l.platform
""")
        .param(u.owner())
        .query()
        .listOfRows();
  }

  @PostMapping("/api/account/links")
  void link(@AuthenticationPrincipal Identity u, @RequestBody Link input) {
    String handle = field(input.handle, 100);
    if (!handle.matches("[a-zA-Z0-9_.-]+")
        || !db.sql("select exists(select 1 from platform_capability where slug=?)")
            .param(field(input.platform, 30))
            .query(Boolean.class)
            .single()) throw failure(HttpStatus.BAD_REQUEST);
    db.sql("select id from member where id=? for update")
        .param(u.owner())
        .query(UUID.class)
        .single();
    var existing =
        db.sql("select handle from platform_link where owner=? and platform=? and active")
            .params(u.owner(), input.platform)
            .query(String.class)
            .optional();
    if (existing.filter(handle::equals).isPresent()) return;
    db.sql("update platform_link set active=false where owner=? and platform=? and active")
        .params(u.owner(), input.platform)
        .update();
    db.sql("insert into platform_link(owner,platform,handle) values(?,?,?)")
        .params(u.owner(), input.platform, handle)
        .update();
  }

  @DeleteMapping("/api/account/links/{id}")
  void disconnect(@AuthenticationPrincipal Identity u, @PathVariable UUID id) {
    if (db.sql("update platform_link set active=false where owner=? and id=? and active")
            .params(u.owner(), id)
            .update()
        == 0) throw failure(HttpStatus.NOT_FOUND);
  }

  @PostMapping("/api/extension/pair")
  Map<String, String> pair() {
    db.sql("delete from extension_pair where expires<=now()").update();
    String secret = tokens.randomToken(32), code = tokens.randomToken(8);
    db.sql(
            "insert into extension_pair(secret_hash,user_code,expires) values(?,?,now()+interval '3"
                + " minutes')")
        .params(SessionTokens.hash(secret), code)
        .update();
    return Map.of("secret", secret, "code", code);
  }

  @PostMapping("/api/account/extension")
  void approve(@AuthenticationPrincipal Identity u, @RequestBody Code input) {
    if (input.archiveBinding() != null
        && (input.captureLink() == null
            || !db.sql(
                    "select exists(select 1 from github_connection where owner=? and version=? and"
                        + " repository is not null)")
                .params(u.owner(), input.archiveBinding())
                .query(Boolean.class)
                .single())) throw failure(HttpStatus.BAD_REQUEST);
    if (input.captureLink() != null
        && !db.sql(
                "select exists(select 1 from platform_link where id=? and owner=? and active and"
                    + " platform='codeforces')")
            .params(input.captureLink(), u.owner())
            .query(Boolean.class)
            .single()) throw failure(HttpStatus.BAD_REQUEST);
    if (db.sql(
                "update extension_pair set session_id=?, capture_link=?,archive_binding=? where"
                    + " user_code=? and session_id is null and expires>now()")
            .params(u.session(), input.captureLink(), input.archiveBinding(), field(input.code, 16))
            .update()
        != 1) throw failure(HttpStatus.BAD_REQUEST);
  }

  record Binding(UUID session, UUID link, UUID archive) {}

  @PostMapping("/api/extension/exchange")
  Map<String, String> exchange(@RequestBody Exchange input) {
    var session =
        db.sql(
                "delete from extension_pair where secret_hash=? and session_id is not null and"
                    + " expires>now() returning session_id,capture_link,archive_binding")
            .param(SessionTokens.hash(field(input.secret, 64)))
            .query(
                (r, i) ->
                    new Binding(
                        r.getObject(1, UUID.class),
                        r.getObject(2, UUID.class),
                        r.getObject(3, UUID.class)))
            .optional()
            .orElseThrow(() -> failure(HttpStatus.UNAUTHORIZED));
    String token = tokens.randomToken(32);
    db.sql(
            "insert into"
                + " extension_grant(token_hash,session_id,expires,capture_link,archive_binding)"
                + " values(?,?,now()+interval '10 minutes',?,?)")
        .params(SessionTokens.hash(token), session.session(), session.link(), session.archive())
        .update();
    return Map.of("token", token);
  }

  @GetMapping("/api/extension/status")
  Map<String, String> status(
      @RequestHeader(value = "Authorization", defaultValue = "") String bearer) {
    if (!bearer.startsWith("Bearer ")) throw failure(HttpStatus.UNAUTHORIZED);
    String name =
        db.sql(
                "select username from extension_grant g join web_session s on s.id=g.session_id"
                    + " join member m on m.id=s.owner where token_hash=? and g.expires>now() and"
                    + " s.expires>now()")
            .param(SessionTokens.hash(bearer.substring(7)))
            .query(String.class)
            .optional()
            .orElseThrow(() -> failure(HttpStatus.UNAUTHORIZED));
    return Map.of("username", name);
  }

  @DeleteMapping("/api/account/extension")
  void revoke(@AuthenticationPrincipal Identity u) {
    db.sql(
            "delete from extension_pair where session_id in(select id from web_session where"
                + " owner=?)")
        .param(u.owner())
        .update();
    db.sql(
            "delete from extension_grant where session_id in(select id from web_session where"
                + " owner=?)")
        .param(u.owner())
        .update();
  }
}
