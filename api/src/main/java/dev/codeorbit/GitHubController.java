package dev.codeorbit;

import static dev.codeorbit.Archives.fail;
import static dev.codeorbit.SecurityConfiguration.Identity;

import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account/github")
@Transactional
class GitHubController {
  record Callback(String state, String code) {}

  record Target(
      UUID version,
      long installation,
      long repository,
      String name,
      String visibility,
      String branch,
      boolean consent) {}

  record State(
      boolean configured,
      String installUrl,
      Map<String, Object> connection,
      List<Map<String, Object>> jobs,
      List<String> sourcePlatforms) {}

  final Archives archives;
  final GitHub github;
  final JdbcClient db;
  final SessionTokens tokens;

  GitHubController(Archives archives, GitHub github, JdbcClient db, SessionTokens tokens) {
    this.archives = archives;
    this.github = github;
    this.db = db;
    this.tokens = tokens;
  }

  boolean configured() {
    return archives.configured();
  }

  @GetMapping
  State state(@AuthenticationPrincipal Identity user) {
    var connection =
        db
            .sql(
                "select login,version,full_name as repository,visibility,branch from"
                    + " github_connection where owner=?")
            .param(user.owner())
            .query()
            .listOfRows()
            .stream()
            .findFirst()
            .orElse(null);
    var jobs =
        db.sql(
                "select id,path,branch,state,detail,commit_sha as commit,created_at as created from"
                    + " archive_job where owner=? order by created_at desc limit 100")
            .param(user.owner())
            .query()
            .listOfRows();
    return new State(
        configured(),
        configured() ? github.installUrl() : null,
        connection,
        jobs,
        archives.sourcePlatforms());
  }

  @PostMapping("/start")
  Map<String, String> start(@AuthenticationPrincipal Identity user) {
    if (!configured())
      throw fail(HttpStatus.SERVICE_UNAVAILABLE, "GitHub App configuration required");
    String state = tokens.randomToken(32), verifier = tokens.randomToken(48);
    db.sql("delete from github_oauth where expires<=now()").update();
    db.sql(
            """
insert into github_oauth values(?,?,?,now()+interval '10 minutes')
on conflict(session_id) do update set state_hash=excluded.state_hash,verifier=excluded.verifier,expires=excluded.expires
""")
        .params(user.session(), SessionTokens.hash(state), verifier)
        .update();
    return Map.of("url", github.authorize(state, verifier));
  }

  @PostMapping("/callback")
  void callback(@AuthenticationPrincipal Identity user, @RequestBody Callback input) {
    archives.lock(user.owner());
    var verifier =
        db.sql(
                "delete from github_oauth where session_id=? and state_hash=? and expires>now()"
                    + " returning verifier")
            .params(user.session(), SessionTokens.hash(Accounts.field(input.state, 128)))
            .query(String.class)
            .optional()
            .orElseThrow(() -> fail(HttpStatus.BAD_REQUEST, "Authorization expired"));
    var person = github.exchange(Accounts.field(input.code, 256), verifier);
    archives.cancel(user.owner());
    db.sql(
            """
insert into github_connection(owner,github_id,login,user_token,version) values(?,?,?,?,gen_random_uuid())
on conflict(owner) do update set github_id=excluded.github_id,login=excluded.login,user_token=excluded.user_token,
version=excluded.version,installation=null,repository=null,full_name=null,visibility=null,branch=null
""")
        .params(
            user.owner(),
            person.id(),
            person.login(),
            archives.sealToken(user.owner(), person.token()))
        .update();
  }

  String userToken(UUID owner) {
    byte[] encrypted =
        db.sql("select user_token from github_connection where owner=?")
            .param(owner)
            .query((r, i) -> r.getBytes(1))
            .optional()
            .orElseThrow(() -> fail(HttpStatus.CONFLICT, "Connect GitHub first"));
    return archives.token(owner, encrypted);
  }

  @GetMapping("/repositories")
  List<GitHub.Repo> repos(@AuthenticationPrincipal Identity user) {
    return github.choices(userToken(user.owner()));
  }

  @PostMapping("/bind")
  void bind(@AuthenticationPrincipal Identity user, @RequestBody Target target) {
    if (!target.consent
        || target.installation <= 0
        || target.repository <= 0
        || target.branch == null
        || !target.branch.matches("[A-Za-z0-9][A-Za-z0-9._/-]{0,199}")
        || target.branch.contains("..")
        || target.branch.contains("//"))
      throw fail(HttpStatus.BAD_REQUEST, "Review the destination and opt in");
    archives.lock(user.owner());
    var repo =
        github.authority(
            userToken(user.owner()), target.installation, target.repository, target.branch);
    if (!repo.name().equals(target.name) || !repo.visibility().equals(target.visibility))
      throw fail(HttpStatus.CONFLICT, "Repository changed");
    // Verify installation membership and requested token permissions before saving consent.
    github.installation(repo);
    if (db.sql(
                "update github_connection set"
                    + " version=gen_random_uuid(),installation=?,repository=?,full_name=?,visibility=?,branch=?"
                    + " where owner=? and version=?")
            .params(
                repo.installation(),
                repo.id(),
                repo.name(),
                repo.visibility(),
                repo.branch(),
                user.owner(),
                target.version)
            .update()
        != 1) throw fail(HttpStatus.CONFLICT, "Refresh the repository selection");
    archives.cancel(user.owner());
  }

  @DeleteMapping
  void disconnect(@AuthenticationPrincipal Identity user) {
    archives.lock(user.owner());
    archives.cancel(user.owner());
    db.sql("delete from github_oauth where session_id in(select id from web_session where owner=?)")
        .param(user.owner())
        .update();
    db.sql("delete from github_connection where owner=?").param(user.owner()).update();
  }

  @ExceptionHandler(GitHub.Failure.class)
  ResponseEntity<Map<String, String>> upstream(GitHub.Failure e) {
    return ResponseEntity.status(e.status == 429 ? 429 : 422)
        .body(
            Map.of(
                "message",
                "GitHub could not authorize the requested destination. Reconnect or review"
                    + " installation access."));
  }
}
