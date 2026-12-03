package com.codeorbit.submission;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/submissions")
public class SubmissionController {
    private final SubmissionService service;
    private final SubmissionHistory history;
    public SubmissionController(SubmissionService service, SubmissionHistory history) { this.service = service; this.history = history; }

    @PostMapping
    ResponseEntity<SubmissionService.Saved> submit(@AuthenticationPrincipal Long owner, @Valid @RequestBody SubmissionInput body) {
        var result = service.submit(owner, body);
        return ResponseEntity.status(result.duplicate() ? 200 : 201).body(result);
    }
    @GetMapping("/filter-options")
    SubmissionHistory.Options options(@AuthenticationPrincipal Long owner) { return history.options(owner); }

    @GetMapping("/{id}")
    SubmissionService.Detail detail(@AuthenticationPrincipal Long owner, @PathVariable long id) { return service.detail(owner, id); }

    @GetMapping
    SubmissionHistory.Page list(@AuthenticationPrincipal Long owner, @ModelAttribute SubmissionHistory.Filters filters,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size,
            @RequestParam(defaultValue="date") String sort, @RequestParam(defaultValue="desc") String direction) {
        return history.list(owner, filters, page, size, sort, direction);
    }
}
