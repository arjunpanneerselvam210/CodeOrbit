package dev.codeorbit;

import java.sql.Timestamp;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class PracticeStore {
  record Link(UUID id, UUID owner, String platform, String handle) {}

  enum Source {
    PROVIDER,
    EXTENSION,
    VERIFIED_OBSERVATION
  }

  final JdbcClient db;

  PracticeStore(JdbcClient db) {
    this.db = db;
  }

  Link link(UUID owner, UUID id, boolean lock) {
    return db.sql(
            "select platform,handle from platform_link where owner=? and id=? and active"
                + (lock ? " for update" : ""))
        .params(owner, id)
        .query((r, i) -> new Link(id, owner, r.getString(1), r.getString(2)))
        .optional()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  @Transactional
  public void claim(UUID owner, UUID id) {
    int claimed =
        db.sql(
                """
                update member set last_sync_request=clock_timestamp() where id=?
                and (last_sync_request is null or last_sync_request<now()-interval '1 minute')
                """)
            .param(owner)
            .update();
    if (claimed == 0) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
    db.sql("update platform_link set last_attempt=now() where id=? and active").param(id).update();
  }

  public void failed(UUID owner, UUID id) {
    db.sql("update platform_link set sync_failed=true where id=? and owner=? and active")
        .params(id, owner)
        .update();
  }

  @Transactional
  public void save(UUID owner, UUID id, PracticeProvider.Batch batch) {
    var link = link(owner, id, true);
    // Acquire shared catalog rows in a consistent order across concurrent owners.
    var ordered = new ArrayList<>(batch.events());
    ordered.sort(
        Comparator.comparing(
            PracticeProvider.Event::problemId, Comparator.nullsLast(Comparator.naturalOrder())));
    for (var event : ordered) record(link, event, Source.PROVIDER);
    db.sql(
            "insert into"
                + " platform_snapshot(link_id,sampled_at,source,coverage,rating,reported_solved,catalog_solved,catalog_size)"
                + " values(?,?,?,?,?,?,?,?) on conflict do nothing")
        .params(
            id,
            Timestamp.from(batch.sampledAt()),
            batch.source(),
            batch.coverage(),
            batch.rating(),
            batch.reportedSolved(),
            batch.catalog() == null ? null : batch.catalog().solved(),
            batch.catalog() == null ? null : batch.catalog().size())
        .update();
    db.sql("update platform_link set sync_failed=false where id=?").param(id).update();
  }

  @Transactional
  public void observe(UUID owner, UUID id, PracticeProvider.Event event) {
    record(link(owner, id, true), event, Source.EXTENSION);
  }

  @Transactional
  public void verifiedObservation(UUID owner, UUID id, PracticeProvider.Event event) {
    record(link(owner, id, true), event, Source.VERIFIED_OBSERVATION);
  }

  private void record(Link link, PracticeProvider.Event e, Source source) {
    if (!e.accepted()
        || e.submissionId() == null
        || e.submissionId().isBlank()
        || e.problemId() == null
        || e.problemId().isBlank()) return;
    db.sql("insert into platform_problem values(?,?,?,?) on conflict do nothing")
        .params(link.platform, e.problemId(), e.title(), e.difficulty())
        .update();
    for (String topic : new TreeSet<>(e.topics()))
      db.sql("insert into problem_topic values(?,?,?) on conflict do nothing")
          .params(link.platform, e.problemId(), topic)
          .update();
    var at = e.occurredAt() == null ? null : Timestamp.from(e.occurredAt());
    int matched =
        db.sql(
                """
                insert into submission values(?,?,?,?,?,?,?,?,?,?)
                on conflict(owner,link_id,submission_id) do update set
                provider_verified=submission.provider_verified or excluded.provider_verified,
                extension_observed=submission.extension_observed or excluded.extension_observed,
                occurred_at=least(submission.occurred_at,excluded.occurred_at),
                provider_date=least(submission.provider_date,excluded.provider_date)
                where submission.problem_id=excluded.problem_id and submission.language=excluded.language
                """)
            .params(
                link.owner,
                link.id,
                link.platform,
                e.problemId(),
                e.submissionId(),
                e.language(),
                at,
                e.providerDate(),
                source != Source.EXTENSION,
                source != Source.PROVIDER)
            .update();
    if (matched != 1) throw new IllegalArgumentException("Inconsistent submission identity");
    db.sql(
            """
            insert into user_solve values(?,?,?,?,?) on conflict(owner,platform,problem_id) do update set
            first_at=least(user_solve.first_at,excluded.first_at),
            first_provider_date=least(user_solve.first_provider_date,excluded.first_provider_date)
            """)
        .params(link.owner, link.platform, e.problemId(), at, e.providerDate())
        .update();
  }
}
