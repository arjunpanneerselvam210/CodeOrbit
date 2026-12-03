package com.codeorbit.submission;

import com.codeorbit.platform.Platform;
import com.codeorbit.problem.Difficulty;
import com.codeorbit.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
public class SubmissionHistory {
    public record Filters(Platform platform, Verdict status, Difficulty difficulty, String language,
                          String topic, String search, LocalDate from, LocalDate to) {}
    public record Page(List<SubmissionRow> items, int page, int size, long totalItems, long totalPages) {}
    private static final String ROW = """
            select new com.codeorbit.submission.SubmissionRow(s.id,s.platform,p.platformProblemId,p.title,
            p.problemUrl,p.difficulty,s.language,s.status,s.approachNote,s.externalSubmissionId,s.submittedAt)
            """;
    private final EntityManager db;
    private final UserRepository users;
    public SubmissionHistory(EntityManager db, UserRepository users) { this.db = db; this.users = users; }

    @Transactional(readOnly = true)
    public Page list(long owner, Filters filters, int page, int size, String sort, String direction) {
        long offset = (long) page * size;
        if (page < 0 || size < 1 || size > 100 || offset > Integer.MAX_VALUE)
            throw new ResponseStatusException(BAD_REQUEST, "Use a nonnegative page and a size from 1 to 100.");
        String order = orderBy(sort, direction);
        StringBuilder query = new StringBuilder(" from Submission s join s.problem p where s.user.id=:owner");
        Map<String,Object> params = new HashMap<>();
        params.put("owner", owner);
        add(query, params, "s.platform =", "platform", filters.platform());
        add(query, params, "s.status =", "status", filters.status());
        add(query, params, "p.difficulty =", "difficulty", filters.difficulty());
        add(query, params, "lower(s.language) =", "language", lower(filters.language()));
        if (lower(filters.search()) != null) {
            query.append(" and locate(:search, lower(p.title)) > 0");
            params.put("search", lower(filters.search()));
        }
        if (lower(filters.topic()) != null) {
            query.append(" and exists (select t.id from Problem pp join pp.topics t where pp = p and lower(t.name)=:topic)");
            params.put("topic", lower(filters.topic()));
        }
        dateRange(query, params, owner, filters);
        var count = db.createQuery("select count(s)"+query, Long.class);
        var rows = db.createQuery(ROW+query+order, SubmissionRow.class);
        params.forEach(count::setParameter);
        params.forEach(rows::setParameter);
        long total = count.getSingleResult();
        return new Page(rows.setFirstResult((int)offset).setMaxResults(size).getResultList(), page, size, total, (total+size-1)/size);
    }
    public record Options(List<String> languages, List<String> topics) {}
    @Transactional(readOnly = true)
    public Options options(long owner) {
        return new Options(db.createQuery("select distinct s.language from Submission s where s.user.id=:id order by s.language", String.class)
                .setParameter("id", owner).getResultList(), db.createQuery("select t.name from Topic t order by t.name", String.class).getResultList());
    }

    private void dateRange(StringBuilder q, Map<String,Object> params, long owner, Filters f) {
        if (f.from() == null && f.to() == null) return;
        if (f.from() != null && f.to() != null && f.from().isAfter(f.to()))
            throw new ResponseStatusException(BAD_REQUEST, "The end date must be on or after the start date.");
        ZoneId zone = ZoneId.of(users.findById(owner).orElseThrow().getTimezone());
        if (f.from() != null) add(q, params, "s.submittedAt >=", "start", f.from().atStartOfDay(zone).toInstant());
        if (f.to() != null) add(q, params, "s.submittedAt <", "end", f.to().plusDays(1).atStartOfDay(zone).toInstant());
    }
    private static String lower(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase(Locale.ROOT);
    }
    private static void add(StringBuilder q, Map<String,Object> params, String expression, String key, Object value) {
        if (value == null) return;
        q.append(" and ").append(expression).append(" :").append(key);
        params.put(key, value);
    }
    private static String orderBy(String sort, String direction) {
        String field = switch (sort) {
            case "date" -> "s.submittedAt";
            case "problem" -> "lower(p.title)";
            case "platform" -> "s.platform";
            default -> throw new ResponseStatusException(BAD_REQUEST, "Sort by date, problem or platform.");
        };
        if (!List.of("asc", "desc").contains(direction)) throw new ResponseStatusException(BAD_REQUEST, "Use asc or desc.");
        return " order by "+field+" "+direction+", s.id "+direction;
    }
}
