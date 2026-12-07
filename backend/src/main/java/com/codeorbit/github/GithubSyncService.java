package com.codeorbit.github;

import com.codeorbit.submission.*;
import com.codeorbit.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class GithubSyncService {
    private static final String MISSING_STATEMENT = "Problem statement unavailable. Follow the problem link above.";
    public enum Action { KEEP_BOTH, REPLACE, SKIP }
    public record SyncView(String status, String filePath, String commitUrl, String message,
                           String code, String existingFile, List<String> options) {}
    public record HistoryRow(long id, long submissionId, String problem, String language, String filePath,
                             String status, String commitUrl, Instant syncedAt, String error, int retryCount) {}
    public record HistoryPage(List<HistoryRow> items, int page, int size, long totalItems, int totalPages) {}
    private final EntityManager db;
    private final UserRepository users;
    private final GithubStore accounts;
    private final RepositoryStore repositories;
    private final SyncStore records;
    private final GithubAccountService accountService;
    private final GithubClient github;
    private final LeetCodeProblemDetails problemDetails;
    private final PlatformProblemStatements platformStatements;
    private final com.codeorbit.notification.PushService push;
    private final GithubPathBuilder paths = new GithubPathBuilder();
    public GithubSyncService(EntityManager db, UserRepository users, GithubStore accounts, RepositoryStore repositories,
                             SyncStore records, GithubAccountService accountService, GithubClient github, com.codeorbit.notification.PushService push,
                             LeetCodeProblemDetails problemDetails, PlatformProblemStatements platformStatements) {
        this.db=db;this.users=users;this.accounts=accounts;this.repositories=repositories;this.records=records;
        this.accountService=accountService;this.github=github;this.push=push;this.problemDetails=problemDetails;this.platformStatements=platformStatements;
    }
    @Transactional
    public SyncView sync(long owner, long submissionId, Action action, boolean automatic) {
        users.lockById(owner).orElseThrow();
        Submission submission=db.createQuery("select s from Submission s join fetch s.problem where s.id=:id and s.user.id=:owner",Submission.class)
                .setParameter("id",submissionId).setParameter("owner",owner).getResultStream().findFirst()
                .orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Submission was not found."));
        if (submission.getStatus()!=Verdict.ACCEPTED) throw new ResponseStatusException(BAD_REQUEST,"Only accepted submissions can be synced.");
        var account=accounts.findByUserId(owner).filter(a -> !a.getEncryptedAccessToken().isBlank());
        if (automatic && (account.isEmpty() || !account.get().isAutoSync()))
            return view("SKIPPED",null,null,account.isEmpty()?"Connect GitHub to sync.":"Auto sync is off.");
        var record=records.findBySubmissionId(submissionId).orElseGet(()->{
            GithubSyncRecord r=new GithubSyncRecord();r.setSubmission(submission);return records.save(r);
        });
        if (record.getSyncStatus()==GithubSyncRecord.Status.SYNCED)
            return view("SYNCED",record.getFilePath(),record.getCommitUrl(),"Already synced.");
        if (record.getSyncStatus()==GithubSyncRecord.Status.SKIPPED && action==null)
            return view("SKIPPED",record.getFilePath(),record.getCommitUrl(),record.getLastError());
        if (account.isEmpty()) return fail(record,"Connect GitHub to sync.");
        GithubRepository repo=record.getRepository();
        var selected=repositories.findByGithubAccountIdAndSelectedTrue(account.get().getId()).orElse(null);
        if (repo==null) repo=selected;
        else if (repo.getGithubAccount()==null && selected!=null
                && repo.getOwnerLogin().equals(selected.getOwnerLogin())
                && repo.getRepositoryName().equals(selected.getRepositoryName())) repo=selected;
        if (repo==null || repo.getGithubAccount()==null || !repo.getGithubAccount().getId().equals(account.get().getId()))
            return fail(record,"Reconnect GitHub and select the original repository to retry.");
        if (submission.getSourceCode()==null || submission.getSourceCode().isBlank()) return fail(record,"This submission has no source code to sync.");
        record.setRepository(repo);
        if (action!=null) record.setConflictAction(action.name());
        try {
            return push(record, account.get(), action);
        } catch (RestClientResponseException e) {
            String error = switch(e.getStatusCode().value()) {
                case 401 -> "GitHub token was revoked or expired. Reconnect GitHub.";
                case 403,429 -> rateLimitMessage(e);
                case 404 -> "GitHub repository is unavailable. Check access.";
                case 409,422 -> "GitHub file changed during sync. Retry to check the latest version.";
                default -> "GitHub request failed (HTTP "+e.getStatusCode().value()+").";
            };
            return fail(record,error);
        } catch (RestClientException e) {
            return fail(record,"Could not reach GitHub. Retry when connected.");
        } catch (ResponseStatusException e) {
            return fail(record,e.getReason());
        } catch (IllegalArgumentException e) {
            return fail(record,"Could not prepare the solution or decrypt the GitHub token.");
        }
    }
    private static String rateLimitMessage(RestClientResponseException error) {
        var headers=error.getResponseHeaders();
        String message="GitHub denied the request or rate limit was reached.";
        if (headers==null) return message;
        String retry=headers.getFirst("Retry-After");
        String remaining=headers.getFirst("X-RateLimit-Remaining");
        if (retry!=null) message += " Retry after "+retry+" seconds.";
        if (remaining!=null) message += " Remaining requests: "+remaining+".";
        return message;
    }
    private SyncView push(GithubSyncRecord record, GithubAccount account, Action action) {
        Submission s=record.getSubmission(); var problem=s.getProblem(); var repo=record.getRepository();
        String token=accountService.token(account);
        var details=problemDetails.fetch(problem);
        details.ifPresent(data -> {
            if (problem.getDifficulty() == null)
                problem.setDifficulty(com.codeorbit.problem.Difficulty.valueOf(data.difficulty().toUpperCase(java.util.Locale.ROOT)));
            if (!data.topics().isEmpty()) {
                var topics=db.createQuery("from Topic where name in :names", com.codeorbit.problem.Topic.class)
                        .setParameter("names", data.topics()).getResultList();
                problem.getTopics().addAll(topics);
            }
        });
        String pathId=details.map(LeetCodeProblemDetails.Details::number).orElse(problem.getPlatformProblemId());
        String folder=paths.folder(s.getPlatform(),pathId,problem.getTitle());
        String base=paths.solution(s.getPlatform(),pathId,problem.getTitle(),s.getLanguage(),s.getSubmittedAt(),1);
        String chosen=record.getFilePath();
        if (chosen!=null) folder=chosen.substring(0,chosen.lastIndexOf('/'));
        JsonNode existing=null;
        if (chosen==null) {
            existing=github.contents(token,repo.getOwnerLogin(),repo.getRepositoryName(),base,repo.getDefaultBranch());
            if (existing!=null && SubmissionService.hash(GithubClient.decode(existing)).equals(s.getCodeHash())) {
                record.setSyncStatus(GithubSyncRecord.Status.SKIPPED);record.setFilePath(base);
                record.setLastError("Already synced, no changes.");return view("SKIPPED",base,null,record.getLastError());
            }
            if (existing!=null && action==null) {
                record.setSyncStatus(GithubSyncRecord.Status.CONFLICT);
                return new SyncView("CONFLICT",null,null,"A solution in this language already exists.",
                        "SAME_LANGUAGE_EXISTS",base,List.of("KEEP_BOTH","REPLACE","SKIP"));
            }
            if (existing!=null && action==Action.SKIP) {
                record.setSyncStatus(GithubSyncRecord.Status.SKIPPED);record.setFilePath(base);record.setLastError("Skipped by user.");
                return view("SKIPPED",base,null,record.getLastError());
            }
            chosen=base;
            if (existing!=null && action==Action.KEEP_BOTH) {
                int version=2;
                boolean available=false;
                while (version <= 21) {
                    chosen=paths.solution(s.getPlatform(),pathId,problem.getTitle(),s.getLanguage(),s.getSubmittedAt(),version++);
                    JsonNode candidate=github.contents(token,repo.getOwnerLogin(),repo.getRepositoryName(),chosen,repo.getDefaultBranch());
                    if (candidate==null) { available=true; break; }
                    if (SubmissionService.hash(GithubClient.decode(candidate)).equals(s.getCodeHash())) {
                        record.setSyncStatus(GithubSyncRecord.Status.SKIPPED);record.setFilePath(chosen);
                        record.setLastError("Already synced, no changes.");
                        return view("SKIPPED",chosen,null,record.getLastError());
                    }
                }
                if (!available)
                    throw new IllegalStateException("Too many existing versions of this solution.");
                existing=null;
            }
            record.setFilePath(chosen);
        } else {
            existing=github.contents(token,repo.getOwnerLogin(),repo.getRepositoryName(),chosen,repo.getDefaultBranch());
        }
        if (!record.isSolutionWritten()) {
            if (existing==null || !SubmissionService.hash(GithubClient.decode(existing)).equals(s.getCodeHash())) {
                if (existing!=null && !"REPLACE".equals(record.getConflictAction()))
                    throw new IllegalArgumentException("Target changed.");
                JsonNode result=github.putContents(token,repo.getOwnerLogin(),repo.getRepositoryName(),chosen,repo.getDefaultBranch(),
                        "Add "+s.getPlatform()+": "+problem.getTitle()+" ("+s.getLanguage()+")",s.getSourceCode(),
                        existing==null?null:existing.path("sha").asText());
                record.setCommitSha(result.path("commit").path("sha").asText());
                record.setCommitUrl(result.path("commit").path("html_url").asText());
            }
            record.setSolutionWritten(true);
        }
        String readmePath=folder+"/README.md";
        JsonNode readme=github.contents(token,repo.getOwnerLogin(),repo.getRepositoryName(),readmePath,repo.getDefaultBranch());
        String old=readme==null?"":GithubClient.decode(readme);
        String marker="<!-- codeorbit-submission-"+s.getId()+" -->";
        if (!old.contains(marker)) {
            var statement = (old.isBlank() || hasGeneratedPlaceholder(old) || hasLegacyCodeChefReadme(old, s)) && s.getPlatform()!=com.codeorbit.platform.Platform.LEETCODE
                    ? platformStatements.fetch(problem) : Optional.<PlatformProblemStatements.Details>empty();
            statement.map(PlatformProblemStatements.Details::difficulty).filter(Objects::nonNull)
                    .map(value -> value.toUpperCase(Locale.ROOT))
                    .filter(value -> Set.of("EASY", "MEDIUM", "HARD").contains(value))
                    .filter(value -> problem.getDifficulty() == null)
                    .ifPresent(value -> problem.setDifficulty(com.codeorbit.problem.Difficulty.valueOf(value)));
            String text=readme(old,s,marker,details,statement);
            github.putContents(token,repo.getOwnerLogin(),repo.getRepositoryName(),readmePath,repo.getDefaultBranch(),
                    "Update notes for "+problem.getTitle(),text,readme==null?null:readme.path("sha").asText());
        }
        record.setSyncStatus(GithubSyncRecord.Status.SYNCED);record.setLastError(null);record.setSyncedAt(Instant.now());
        return view("SYNCED",chosen,record.getCommitUrl(),"Solution synced.");
    }
    private static boolean hasGeneratedPlaceholder(String readme) {
        return readme.startsWith("# [") && readme.contains("\n\n---\n\n" + MISSING_STATEMENT + "\n")
                && readme.contains("<!-- codeorbit-submission-");
    }
    private static boolean hasLegacyCodeChefReadme(String readme, Submission submission) {
        var p = submission.getProblem();
        return submission.getPlatform() == com.codeorbit.platform.Platform.CODECHEF
                && readme.startsWith("# " + p.getTitle() + "\n\nPlatform: CODECHEF\n\n")
                && readme.contains("\n\nProblem: " + p.getProblemUrl() + "\n")
                && !readme.contains("\n## Problem statement\n");
    }
    static String readme(String previous, Submission submission, String marker, Optional<LeetCodeProblemDetails.Details> details, Optional<PlatformProblemStatements.Details> platformStatement) {
        var p=submission.getProblem();
        String difficulty=platformStatement.map(PlatformProblemStatements.Details::difficulty)
                .or(() -> details.map(LeetCodeProblemDetails.Details::difficulty))
                .orElse(p.getDifficulty()==null?"Not available":p.getDifficulty().toString());
        {
            String heading=details.map(d->d.number()+". ").orElse("")+p.getTitle();
            String statement=details.map(LeetCodeProblemDetails.Details::statement).or(() -> platformStatement.map(PlatformProblemStatements.Details::statement))
                    .orElse(MISSING_STATEMENT);
            String intro=previous.isBlank()?"# ["+heading+"]("+p.getProblemUrl()+")\n\n## "+difficulty+"\n\n---\n\n"+statement+"\n":previous;
            if (hasGeneratedPlaceholder(intro) && !statement.equals(MISSING_STATEMENT))
                intro=intro.replace("\n\n---\n\n" + MISSING_STATEMENT + "\n", "\n\n---\n\n" + statement + "\n");
            if (hasLegacyCodeChefReadme(intro, submission) && !statement.equals(MISSING_STATEMENT)) {
                String link = "\n\nProblem: " + p.getProblemUrl() + "\n";
                intro = intro.replace(link, link + "\n## Problem statement\n\n" + statement + "\n");
            }
            String note=submission.getApproachNote();
            return intro.stripTrailing()+"\n\n"+marker+"\n"+
                    (note==null || note.isBlank()?"":"\n## "+submission.getLanguage()+" — "+submission.getSubmittedAt()+"\n\n"+note+"\n");
        }
    }
    private SyncView fail(GithubSyncRecord record,String error) {
        record.setSyncStatus(GithubSyncRecord.Status.FAILED);record.setLastError(error);
        var notification = new com.codeorbit.notification.Notification();
        notification.setUser(record.getSubmission().getUser());
        notification.setType(com.codeorbit.notification.Notification.Type.SYNC_FAILED);
        notification.setMessage("GitHub sync failed: " + error);
        db.persist(notification);
        push.sendToUser(record.getSubmission().getUser().getId(), "GitHub sync failed", error, "/github");
        return view("FAILED",record.getFilePath(),record.getCommitUrl(),error);
    }
    private static SyncView view(String status,String path,String url,String message) {
        return new SyncView(status,path,url,message,null,null,List.of());
    }
    @Transactional
    public SyncView retry(long owner,long id) {
        users.lockById(owner).orElseThrow();
        var record=records.findByIdAndSubmissionUserId(id,owner).orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Sync record was not found."));
        if (record.getSyncStatus()!=GithubSyncRecord.Status.FAILED) throw new ResponseStatusException(BAD_REQUEST,"Only failed syncs can be retried.");
        record.setRetryCount(record.getRetryCount()+1);
        return sync(owner,record.getSubmission().getId(),record.getConflictAction()==null?null:Action.valueOf(record.getConflictAction()),false);
    }
    public record SubmissionSync(String status, String commitUrl) {}
    @Transactional(readOnly=true)
    public Map<Long,SubmissionSync> submissionStatuses(long owner, List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        Map<Long,SubmissionSync> result = new HashMap<>();
        for (var record : records.findBySubmissionUserIdAndSubmissionIdIn(owner, ids))
            result.put(record.getSubmission().getId(), new SubmissionSync(record.getSyncStatus().name(),record.getCommitUrl()));
        return result;
    }
    public record Summary(long totalSynced, long successful, long failed, Instant lastSync) {}
    @Transactional(readOnly=true)
    public Summary summary(long owner) {
        Long successful=db.createQuery("select count(r) from GithubSyncRecord r where r.submission.user.id=:owner and r.syncStatus=:status",Long.class)
                .setParameter("owner",owner).setParameter("status",GithubSyncRecord.Status.SYNCED).getSingleResult();
        Long failed=db.createQuery("select count(r) from GithubSyncRecord r where r.submission.user.id=:owner and r.syncStatus=:status",Long.class)
                .setParameter("owner",owner).setParameter("status",GithubSyncRecord.Status.FAILED).getSingleResult();
        Instant last=db.createQuery("select max(r.syncedAt) from GithubSyncRecord r where r.submission.user.id=:owner",Instant.class)
                .setParameter("owner",owner).getSingleResult();
        return new Summary(successful,successful,failed,last);
    }
    @Transactional(readOnly=true)
    public HistoryPage history(long owner,int page,int size) {
        if(page<0 || size<1 || size>100) throw new ResponseStatusException(BAD_REQUEST,"Invalid page or size.");
        var result=records.findBySubmissionUserIdOrderByIdDesc(owner,PageRequest.of(page,size));
        var items=result.stream().map(r->new HistoryRow(r.getId(),r.getSubmission().getId(),r.getSubmission().getProblem().getTitle(),
                r.getSubmission().getLanguage(),r.getFilePath(),r.getSyncStatus().name(),r.getCommitUrl(),r.getSyncedAt(),r.getLastError(),r.getRetryCount())).toList();
        return new HistoryPage(items,page,size,result.getTotalElements(),result.getTotalPages());
    }
}
