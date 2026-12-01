package dev.codeorbit;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/account/dashboard")
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class DashboardController {
  private final JdbcClient db;

  DashboardController(JdbcClient db) {
    this.db = db;
  }

  record Breakdown(String platform, String label, long count) {}

  record Summary(
      long solved,
      long submissions,
      List<Map<String, Object>> platforms,
      List<Breakdown> difficulties,
      List<Breakdown> topics,
      List<Breakdown> languages) {}

  record Activity(List<Map<String, Object>> entries, boolean hasNext) {}

  private List<Breakdown> breakdown(String sql, UUID owner) {
    return db.sql(sql).param(owner).query(Breakdown.class).list();
  }

  @GetMapping
  Summary summary(@AuthenticationPrincipal SecurityConfiguration.Identity user) {
    UUID owner = user.owner();
    var platforms =
        db.sql(
                """
                with solves as (
                  select platform,count(*) solved from user_solve where owner=:owner group by platform
                ), events as (
                  select platform,count(*) events,min(coalesce((occurred_at at time zone m.zone)::date,provider_date)) oldest,
                    max(coalesce((occurred_at at time zone m.zone)::date,provider_date)) newest
                  from submission s join member m on m.id=s.owner where s.owner=:owner group by platform
                )
                select c.slug,c.display_name as name,c.availability,l.handle,l.sync_failed as "syncFailed",
                  snap.sampled_at as "lastSync",snap.coverage,snap.rating,
                  case when snap.sampled_at between now()-interval '24 hours' and now() then snap.catalog_solved end as "catalogSolved",
                  case when snap.sampled_at between now()-interval '24 hours' and now() then snap.catalog_size end as "catalogSize",
                  coalesce(s.solved,0) solved,coalesce(e.events,0) submissions,e.oldest,e.newest
                from platform_capability c left join solves s on s.platform=c.slug
                left join events e on e.platform=c.slug
                left join platform_link l on l.platform=c.slug and l.owner=:owner and l.active
                left join lateral (select * from platform_snapshot where link_id=l.id order by sampled_at desc limit 1) snap on true
                order by c.display_order
                """)
            .param("owner", owner)
            .query()
            .listOfRows();
    long solved = 0, submissions = 0;
    for (var row : platforms) {
      solved += ((Number) row.get("solved")).longValue();
      submissions += ((Number) row.get("submissions")).longValue();
    }
    return new Summary(
        solved,
        submissions,
        platforms,
        breakdown(
            """
            select platform,coalesce(difficulty,'Unknown') label,count(*) count
            from user_solve join platform_problem using(platform,problem_id)
            where owner=? group by platform,difficulty order by platform,count desc,label
            """,
            owner),
        breakdown(
            """
            select platform,label,count(*) count from user_solve join problem_topic using(platform,problem_id)
            where owner=? group by platform,label order by platform,count desc,label
            """,
            owner),
        breakdown(
            """
            select platform,language label,count(*) count from submission where owner=?
            group by platform,language order by platform,count desc,label
            """,
            owner));
  }

  @GetMapping("/activity")
  Activity activity(
      @AuthenticationPrincipal SecurityConfiguration.Identity user,
      @RequestParam(defaultValue = "0") int page) {
    if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    var rows =
        db.sql(
                """
                select s.platform,c.display_name as name,l.handle,s.problem_id as "problemId",p.title,s.language,
                  s.occurred_at as instant,coalesce((s.occurred_at at time zone m.zone)::date,s.provider_date)::text as day,
                  s.link_id as "linkId",s.submission_id as "submissionId"
                from submission s join member m on m.id=s.owner join platform_link l on l.id=s.link_id
                join platform_problem p on p.platform=s.platform and p.problem_id=s.problem_id
                join platform_capability c on c.slug=s.platform where s.owner=?
                order by day desc,s.occurred_at desc nulls last,s.link_id,s.submission_id limit 21 offset ?
                """)
            .params(user.owner(), 20L * page)
            .query()
            .listOfRows();
    return new Activity(rows.subList(0, Math.min(rows.size(), 20)), rows.size() > 20);
  }
}
