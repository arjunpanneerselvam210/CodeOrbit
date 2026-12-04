package com.codeorbit.submission;

import jakarta.validation.Valid;
import com.codeorbit.github.GithubSyncService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/submissions")
public class SubmissionController {
    private final SubmissionService service;
    private final SubmissionHistory history;
    private final GithubSyncService github;
    public SubmissionController(SubmissionService service, SubmissionHistory history, GithubSyncService github) { this.service = service; this.history = history; this.github = github; }

    public record SubmissionResponse(SubmissionRow submission, boolean duplicate, boolean newUniqueProblem,
                                     GithubSyncService.SyncView sync) {}
    @PostMapping
    ResponseEntity<SubmissionResponse> submit(@AuthenticationPrincipal Long owner, @Valid @RequestBody SubmissionInput body) {
        var result = service.submit(owner, body);
        GithubSyncService.SyncView sync = null;
        if (result.submission().status() == Verdict.ACCEPTED && !Boolean.TRUE.equals(body.skipAutoSync()) && (!result.duplicate() || result.sourceAdded() || body.conflictAction() != null)) {
            try { sync = github.sync(owner, result.submission().id(), body.conflictAction(), body.conflictAction() == null); }
            catch (RuntimeException e) {
                sync = new GithubSyncService.SyncView("FAILED", null, null, "Submission saved. GitHub sync failed.", null, null, java.util.List.of());
            }
        }
        return ResponseEntity.status(result.duplicate() ? 200 : 201)
                .body(new SubmissionResponse(result.submission(), result.duplicate(), result.newUniqueProblem(), sync));
    }
    @GetMapping("/filter-options")
    SubmissionHistory.Options options(@AuthenticationPrincipal Long owner) { return history.options(owner); }

    @GetMapping("/{id}")
    SubmissionService.Detail detail(@AuthenticationPrincipal Long owner, @PathVariable long id) { return service.detail(owner, id); }

    public record HistoryItem(long id, com.codeorbit.platform.Platform platform, String platformProblemId,
                              String title, String problemUrl, com.codeorbit.problem.Difficulty difficulty,
                              String language, Verdict status, String approachNote, String externalSubmissionId,
                              java.time.Instant submittedAt, String syncStatus, String commitUrl) {}
    public record HistoryPage(java.util.List<HistoryItem> items, int page, int size, long totalItems, long totalPages) {}
    @GetMapping
    HistoryPage list(@AuthenticationPrincipal Long owner, @ModelAttribute SubmissionHistory.Filters filters,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size,
            @RequestParam(defaultValue="date") String sort, @RequestParam(defaultValue="desc") String direction) {
        var result = history.list(owner, filters, page, size, sort, direction);
        var statuses = github.submissionStatuses(owner, result.items().stream().map(SubmissionRow::id).toList());
        var items = result.items().stream().map(s -> {
            var sync = statuses.get(s.id());
            return new HistoryItem(s.id(),s.platform(),s.platformProblemId(),s.title(),s.problemUrl(),s.difficulty(),
                    s.language(),s.status(),s.approachNote(),s.externalSubmissionId(),s.submittedAt(),
                    sync == null ? null : sync.status(),sync == null ? null : sync.commitUrl());
        }).toList();
        return new HistoryPage(items,result.page(),result.size(),result.totalItems(),result.totalPages());
    }
}
