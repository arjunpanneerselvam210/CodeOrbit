package com.codeorbit.analytics;

import com.codeorbit.github.LeetCodeProblemDetails;
import com.codeorbit.github.PlatformProblemStatements;
import com.codeorbit.platform.Platform;
import com.codeorbit.problem.*;
import jakarta.persistence.EntityManager;
import java.util.Locale;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
public class ProblemMetadataRefresh {
    private final EntityManager db;
    private final LeetCodeProblemDetails details;
    private final PlatformProblemStatements statements;
    private final TransactionTemplate transactions;
    public ProblemMetadataRefresh(EntityManager db, LeetCodeProblemDetails details, PlatformProblemStatements statements, TransactionTemplate transactions) {
        this.db=db; this.details=details; this.statements=statements; this.transactions=transactions;
    }
    public record Result(int attempted, int updated, long nextAfter, boolean hasMore) {}
    @PostMapping("/api/analytics/refresh-platform-difficulty")
    public Result refreshPlatformDifficulty(@AuthenticationPrincipal Long user, @RequestParam(defaultValue="0") long after) {
        if (after < 0) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid cursor");
        var problems=db.createQuery("select distinct p from UserProblem up join up.problem p where up.user.id=:user and p.platform in :platforms and p.id>:after and p.difficulty is null order by p.id",Problem.class)
                .setParameter("user",user).setParameter("platforms",java.util.List.of(Platform.GFG,Platform.HACKERRANK)).setParameter("after",after).setMaxResults(11).getResultList();
        boolean more=problems.size()>10; var batch=problems.subList(0,Math.min(10,problems.size()));
        int updated=0; long next=after;
        for (var candidate:batch) {
            next=candidate.getId();
            var fetched=statements.fetch(candidate);
            String level=fetched.map(PlatformProblemStatements.Details::difficulty).orElse("").toUpperCase(Locale.ROOT);
            if (!java.util.Set.of("EASY","MEDIUM","HARD").contains(level)) continue;
            Boolean changed=transactions.execute(status -> {
                var rows=db.createQuery("select p from UserProblem up join up.problem p where up.user.id=:user and p.id=:id",Problem.class)
                        .setParameter("user",user).setParameter("id",candidate.getId()).getResultList();
                if (rows.isEmpty() || rows.get(0).getDifficulty()!=null) return false;
                rows.get(0).setDifficulty(Difficulty.valueOf(level)); return true;
            });
            if (Boolean.TRUE.equals(changed)) updated++;
        }
        return new Result(batch.size(),updated,next,more);
    }
    @PostMapping("/api/analytics/refresh-leetcode-metadata")
    public Result refresh(@AuthenticationPrincipal Long user, @RequestParam(defaultValue="0") long after) {
        if (after < 0) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid cursor");
        var problems=db.createQuery("select distinct p from UserProblem up join up.problem p where up.user.id=:user and p.platform=:platform and p.id>:after and (p.difficulty is null or p.topics is empty) order by p.id", Problem.class)
                .setParameter("user",user).setParameter("platform",Platform.LEETCODE).setParameter("after",after).setMaxResults(11).getResultList();
        boolean more=problems.size()>10;
        var batch=problems.subList(0,Math.min(10,problems.size()));
        int updated=0; long next=after;
        for (var candidate:batch) {
            next=candidate.getId();
            var fetched=details.fetch(candidate);
            if (fetched.isEmpty()) continue;
            var data=fetched.get();
            Boolean changed=transactions.execute(status -> {
                var rows=db.createQuery("select p from UserProblem up join up.problem p where up.user.id=:user and p.id=:id",Problem.class)
                        .setParameter("user",user).setParameter("id",candidate.getId()).getResultList();
                if (rows.isEmpty()) return false;
                var p=rows.get(0); boolean modified=false;
                if(p.getDifficulty()==null) { p.setDifficulty(Difficulty.valueOf(data.difficulty().toUpperCase(Locale.ROOT))); modified=true; }
                if(!data.topics().isEmpty()) {
                    var known=db.createQuery("from Topic where name in :names",Topic.class).setParameter("names",data.topics()).getResultList();
                    modified|=p.getTopics().addAll(known);
                }
                return modified;
            });
            if (Boolean.TRUE.equals(changed)) updated++;
        }
        return new Result(batch.size(),updated,next,more);
    }
}
