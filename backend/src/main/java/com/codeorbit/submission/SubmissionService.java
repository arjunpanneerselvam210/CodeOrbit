package com.codeorbit.submission;

import com.codeorbit.activity.DailyActivity;
import com.codeorbit.auth.JwtUtil;
import com.codeorbit.platform.*;
import com.codeorbit.problem.*;
import com.codeorbit.user.*;
import jakarta.persistence.*;
import java.time.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
public class SubmissionService {
    private final EntityManager db;
    private final UserRepository users;
    private final PlatformRepository accounts;

    public SubmissionService(EntityManager db, UserRepository users, PlatformRepository accounts) {
        this.db = db;
        this.users = users;
        this.accounts = accounts;
    }

    public record Saved(SubmissionRow submission, boolean duplicate, boolean newUniqueProblem) {}
    public record Detail(SubmissionRow submission, String sourceCode) {}

    public Saved submit(long userId, SubmissionInput input) {
        if (input.sourceCode() == null || input.sourceCode().isBlank())
            throw new ResponseStatusException(BAD_REQUEST, "sourceCode: enter the submitted code.");
        User owner = users.lockById(userId).orElseThrow();
        var account = accounts.findByUserIdAndPlatform(userId, input.platform()).orElse(null);
        return save(owner, account, input);
    }

    public Saved importCodeforces(long ownerId, long accountId, SubmissionInput input) {
        User owner = users.lockById(ownerId).orElseThrow();
        var account = accounts.findByIdAndUserId(accountId, ownerId).orElseThrow(() ->
                new ResponseStatusException(NOT_FOUND, "Platform account was disconnected."));
        return save(owner, account, input);
    }

    private Saved save(User owner, PlatformAccount account, SubmissionInput input) {
        var existing = db.createQuery("""
                select s from Submission s where s.user = :owner and s.platform = :platform
                and s.externalSubmissionId = :external
                """, Submission.class).setParameter("owner", owner).setParameter("platform", input.platform())
                .setParameter("external", input.externalSubmissionId()).getResultList();
        if (!existing.isEmpty()) return new Saved(SubmissionRow.from(existing.get(0)), true, false);
        Problem problem = findProblem(input);
        Submission row = record(owner, account, problem, input);
        boolean accepted = row.getStatus() == Verdict.ACCEPTED;
        boolean first = accepted && updateSolved(owner, problem, row.getSubmittedAt());
        updateActivity(row, owner, accepted);
        // Phase 4 can queue GitHub sync here. Phase 6 will recalculate the streak after acceptance.
        return new Saved(SubmissionRow.from(row), false, first);
    }

    private Problem findProblem(SubmissionInput in) {
        // A different user can submit the same previously unseen problem concurrently.
        db.createNativeQuery("""
                insert into problems (platform, platform_problem_id, title, problem_url)
                values (:platform, :key, :title, :url) on conflict do nothing
                """).setParameter("platform", in.platform().name()).setParameter("key", in.platformProblemId())
                .setParameter("title", in.title()).setParameter("url", in.problemUrl()).executeUpdate();
        var problem = db.createQuery("from Problem where platform = :p and platformProblemId = :key", Problem.class)
                .setParameter("p", in.platform()).setParameter("key", in.platformProblemId())
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getSingleResult();
        if (problem.getTitle().isBlank()) problem.setTitle(in.title());
        if (problem.getDifficulty() == null) problem.setDifficulty(in.difficulty());
        if (in.topics() != null && !in.topics().isEmpty()) {
            var known = db.createQuery("from Topic where name in :names", Topic.class)
                    .setParameter("names", in.topics()).getResultList();
            problem.getTopics().addAll(known);
        }
        return problem;
    }

    private Submission record(User owner, PlatformAccount account, Problem problem, SubmissionInput in) {
        Submission row = new Submission();
        row.setUser(owner);
        row.setPlatformAccount(account);
        row.setProblem(problem);
        row.setPlatform(in.platform());
        row.setExternalSubmissionId(in.externalSubmissionId());
        row.setLanguage(in.language());
        row.setStatus(in.status());
        row.setApproachNote(in.approachNote());
        row.setSourceCode(in.sourceCode());
        if (in.sourceCode() != null) row.setCodeHash(hash(in.sourceCode()));
        row.setCreatedAt(Instant.now());
        row.setSubmittedAt(in.submittedAt() == null ? row.getCreatedAt() : in.submittedAt());
        db.persist(row);
        return row;
    }

    public static String hash(String source) {
        String normalized = source.lines().map(String::stripTrailing).collect(Collectors.joining("\n")).stripTrailing();
        return JwtUtil.hash(normalized);
    }

    private boolean updateSolved(User user, Problem problem, Instant time) {
        var rows = db.createQuery("from UserProblem where user = :u and problem = :p", UserProblem.class)
                .setParameter("u", user).setParameter("p", problem).getResultList();
        if (!rows.isEmpty()) {
            var solved = rows.get(0);
            if (time.isBefore(solved.getFirstAcceptedAt())) solved.setFirstAcceptedAt(time);
            return false;
        }
        UserProblem solved = new UserProblem();
        solved.setUser(user);
        solved.setProblem(problem);
        solved.setFirstAcceptedAt(time);
        db.persist(solved);
        return true;
    }

    static LocalDate activityDate(Instant time, String timezone) {
        return time.atZone(ZoneId.of(timezone)).toLocalDate();
    }

    private void updateActivity(Submission submission, User user, boolean accepted) {
        LocalDate day = activityDate(submission.getSubmittedAt(), user.getTimezone());
        var rows = db.createQuery("from DailyActivity where user = :u and platform = :p and activityDate = :day", DailyActivity.class)
                .setParameter("u", user).setParameter("p", submission.getPlatform()).setParameter("day", day).getResultList();
        DailyActivity activity = rows.isEmpty() ? new DailyActivity() : rows.get(0);
        activity.setPlatform(submission.getPlatform());
        activity.setUser(user);
        activity.setActivityDate(day);
        if (accepted) activity.setAcceptedCount(activity.getAcceptedCount() + 1);
        else activity.setAttemptedCount(activity.getAttemptedCount() + 1);
        if (rows.isEmpty()) db.persist(activity);
    }

    @Transactional(readOnly = true)
    public Detail detail(long owner, long id) {
        var row = db.createQuery("select s from Submission s join fetch s.problem where s.id=:id and s.user.id=:owner", Submission.class)
                .setParameter("id", id).setParameter("owner", owner).getResultList().stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Submission was not found."));
        return new Detail(SubmissionRow.from(row), row.getSourceCode());
    }
}
