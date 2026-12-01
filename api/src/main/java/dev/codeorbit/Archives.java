package dev.codeorbit;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
class Archives {
  record Selection(UUID link, String submission, String approach, UUID binding, String path) {}

  record Preview(String repository, String visibility, String branch, String path, UUID binding) {}

  record Submission(
      String platform, String handle, String problem, String title, String language) {}

  record Binding(
      UUID version,
      long installation,
      long repository,
      String name,
      String branch,
      String visibility,
      byte[] token) {}

  record Job(
      UUID id,
      UUID owner,
      UUID binding,
      long installation,
      long repository,
      String branch,
      String path,
      byte[] source,
      int attempts) {}

  final JdbcClient db;
  final GitHub github;
  final ArchiveCrypto crypto;
  final List<AcceptedSourceProvider> sources;

  Archives(
      JdbcClient db, GitHub github, ArchiveCrypto crypto, List<AcceptedSourceProvider> sources) {
    this.db = db;
    this.github = github;
    this.crypto = crypto;
    this.sources = sources;
  }

  boolean configured() {
    return crypto.enabled() && github.enabled();
  }

  List<String> sourcePlatforms() {
    return sources.stream().map(AcceptedSourceProvider::platform).toList();
  }

  byte[] sealToken(UUID owner, String token) {
    return crypto.seal("github:" + owner, token.getBytes(StandardCharsets.UTF_8));
  }

  static ResponseStatusException fail(HttpStatus status, String reason) {
    return new ResponseStatusException(status, reason);
  }

  void lock(UUID owner) {
    db.sql("select id from member where id=? for update").param(owner).query(UUID.class).single();
  }

  Binding binding(UUID owner) {
    return db.sql(
            "select version,installation,repository,full_name,branch,visibility,user_token from"
                + " github_connection where owner=? and repository is not null")
        .param(owner)
        .query(
            (r, i) ->
                new Binding(
                    r.getObject(1, UUID.class),
                    r.getLong(2),
                    r.getLong(3),
                    r.getString(4),
                    r.getString(5),
                    r.getString(6),
                    r.getBytes(7)))
        .optional()
        .orElse(null);
  }

  String token(UUID owner, byte[] encrypted) {
    return new String(crypto.open("github:" + owner, encrypted), StandardCharsets.UTF_8);
  }

  void cancel(UUID owner) {
    db.sql(
            "update archive_job set state='disconnected',source=null,detail='Integration changed'"
                + " where owner=? and state='pending'")
        .param(owner)
        .update();
  }

  static String segment(String raw) {
    if (raw == null || raw.length() > 200) throw fail(HttpStatus.BAD_REQUEST, "Invalid name");
    String name = Normalizer.normalize(raw.strip(), Normalizer.Form.NFKC);
    if (!name.matches("[A-Za-z0-9][A-Za-z0-9 _-]{0,79}")
        || name.matches("(?i)CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]"))
      throw fail(
          HttpStatus.BAD_REQUEST,
          "Use a non-reserved name with letters, digits, spaces, underscores or hyphens");
    return name.replaceAll(" +", "-");
  }

  static String extension(String language) {
    String l = language.toLowerCase(Locale.ROOT);
    if (l.startsWith("gnu c++") || l.startsWith("c++") || l.startsWith("clang++")) return "cpp";
    if (l.startsWith("javascript") || l.startsWith("node.js")) return "js";
    if (l.startsWith("python") || l.startsWith("pypy")) return "py";
    if (l.equals("java") || l.matches("java [0-9].*")) return "java";
    return switch (l) {
      case "c" -> "c";
      case "rust" -> "rs";
      case "go" -> "go";
      case "kotlin" -> "kt";
      case "typescript" -> "ts";
      default -> throw fail(HttpStatus.UNPROCESSABLE_ENTITY, "Unsupported source language");
    };
  }

  Submission submission(UUID owner, Selection s) {
    return db.sql(
            """
select a.platform,l.handle,a.problem_id as problem,p.title,a.language from submission a join platform_link l on l.id=a.link_id
join platform_problem p on p.platform=a.platform and p.problem_id=a.problem_id
where a.owner=? and a.link_id=? and a.submission_id=? and a.provider_verified and a.extension_observed and l.active
""")
        .params(owner, s.link, s.submission)
        .query(Submission.class)
        .optional()
        .orElseThrow(() -> fail(HttpStatus.NOT_FOUND, "Accepted submission unavailable"));
  }

  AcceptedSourceProvider provider(String platform) {
    return sources.stream()
        .filter(p -> p.platform().equals(platform))
        .findFirst()
        .orElseThrow(
            () -> fail(HttpStatus.UNPROCESSABLE_ENTITY, "Verified accepted source unavailable"));
  }

  Binding checked(UUID owner, Selection s) {
    Binding b = binding(owner);
    if (b == null || !b.version.equals(s.binding))
      throw fail(HttpStatus.CONFLICT, "Repository selection changed");
    return b;
  }

  Preview preview(UUID owner, Selection s) {
    var b = checked(owner, s);
    var sub = submission(owner, s);
    provider(sub.platform);
    var existing =
        db.sql(
                "select path from archive_job where owner=? and binding=? and link_id=? and"
                    + " submission_id=?")
            .params(owner, b.version, s.link, s.submission)
            .query(String.class)
            .optional();
    if (existing.isPresent())
      return new Preview(b.name, b.visibility, b.branch, existing.get(), b.version);
    String id = segment(sub.problem.replace('/', '-'));
    String title =
        Normalizer.normalize(sub.title, Normalizer.Form.NFKD)
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-|-$", "");
    String prefix =
        "problems/"
            + segment(sub.platform)
            + "/"
            + id
            + (title.isEmpty() ? "" : "-" + title.substring(0, Math.min(70, title.length())))
            + "/"
            + segment(s.approach);
    String ext = "." + extension(sub.language), path = prefix + ext;
    for (int suffix = 2;
        db.sql(
                "select exists(select 1 from archive_job where repository=? and branch=? and"
                    + " lower(path)=lower(?))")
            .params(b.repository, b.branch, path)
            .query(Boolean.class)
            .single();
        suffix++) {
      path = prefix + "-" + suffix + ext;
    }
    return new Preview(b.name, b.visibility, b.branch, path, b.version);
  }

  UUID save(UUID owner, Selection s) {
    lock(owner);
    var b = checked(owner, s);
    var existing =
        db.sql(
                "select id from archive_job where binding=? and owner=? and link_id=? and"
                    + " submission_id=?")
            .params(b.version, owner, s.link, s.submission)
            .query(UUID.class)
            .optional();
    if (existing.isPresent()) return existing.get();
    // Serialize path allocation even for two members authorized for the same repository.
    db.sql("select pg_advisory_xact_lock(?)").param(b.repository).query((r, i) -> true).single();
    var preview = preview(owner, s);
    if (!preview.path.equals(s.path))
      throw fail(HttpStatus.CONFLICT, "Preview the updated destination");
    var sub = submission(owner, s);
    byte[] code =
        provider(sub.platform)
            .acceptedSource(owner, s.link, sub.handle, s.submission, sub.problem, sub.language);
    if (code == null || code.length == 0 || code.length > 262144)
      throw fail(HttpStatus.UNPROCESSABLE_ENTITY, "Verified source missing or too large");
    UUID job = UUID.randomUUID();
    db.sql(
            "insert into"
                + " archive_job(id,owner,link_id,submission_id,binding,installation,repository,branch,path,source)"
                + " values(?,?,?,?,?,?,?,?,?,?)")
        .params(
            job,
            owner,
            s.link,
            s.submission,
            b.version,
            b.installation,
            b.repository,
            b.branch,
            preview.path,
            crypto.seal("job:" + job, code))
        .update();
    return job;
  }

  void expire() {
    db.sql(
            "update archive_job set source=null,state='failed',detail='Upload expired' where"
                + " state='pending' and created_at<now()-interval '24 hours'")
        .update();
  }

  String state(UUID owner, UUID id) {
    return db.sql("select state from archive_job where owner=? and id=?")
        .params(owner, id)
        .query(String.class)
        .single();
  }

  boolean deliverOne() {
    var owner =
        db.sql(
                """
select m.id from member m where exists(select 1 from archive_job j where j.owner=m.id and j.state='pending'
and (j.available_at<=now() or j.created_at<now()-interval '24 hours')) order by m.id limit 1 for update skip locked
""")
            .query(UUID.class)
            .optional();
    if (owner.isEmpty()) return false;
    UUID uid = owner.get();
    db.sql(
            "update archive_job set source=null,state='failed',detail='Upload expired' where"
                + " owner=? and state='pending' and created_at<now()-interval '24 hours'")
        .param(uid)
        .update();
    var next =
        db.sql(
                "select * from archive_job where owner=? and state='pending' and"
                    + " available_at<=now() order by created_at,id limit 1 for update")
            .param(uid)
            .query(
                (r, i) ->
                    new Job(
                        r.getObject("id", UUID.class),
                        uid,
                        r.getObject("binding", UUID.class),
                        r.getLong("installation"),
                        r.getLong("repository"),
                        r.getString("branch"),
                        r.getString("path"),
                        r.getBytes("source"),
                        r.getInt("attempts")))
            .optional();
    if (next.isEmpty()) return true;
    var j = next.get();
    var b = binding(uid);
    if (b == null
        || !b.version.equals(j.binding)
        || b.repository != j.repository
        || b.installation != j.installation
        || !b.branch.equals(j.branch)) {
      cancel(uid);
      return true;
    }
    db.sql("select pg_advisory_xact_lock(?)").param(b.repository).query((r, i) -> true).single();
    try {
      var repo = github.authority(token(uid, b.token), b.installation, b.repository, b.branch);
      if (!repo.visibility().equals(b.visibility) || !repo.name().equals(b.name))
        throw new GitHub.Failure(403, 0);
      String commit =
          github.deliver(
              github.installation(repo), repo, j.path, j.id, crypto.open("job:" + j.id, j.source));
      db.sql(
              "update archive_job set source=null,state='synced',commit_sha=?,detail=null where"
                  + " id=?")
          .params(commit, j.id)
          .update();
    } catch (GitHub.Failure e) {
      if (e.retry() && j.attempts < 4) {
        db.sql(
                "update archive_job set attempts=attempts+1,available_at=now()+? * interval '1"
                    + " second',detail='Waiting to retry' where id=?")
            .params(Math.max(e.delay, 5L << j.attempts), j.id)
            .update();
      } else {
        String detail =
            switch (e.status) {
              case 401, 404 -> "Access or destination unavailable";
              case 403, 422 -> "Write permission or branch policy denied";
              case 409 -> "Destination already occupied";
              default -> "Delivery failed";
            };
        db.sql(
                "update archive_job set state='failed',source=null,detail=?,attempts=attempts+1"
                    + " where id=?")
            .params(detail, j.id)
            .update();
      }
    }
    return true;
  }
}
