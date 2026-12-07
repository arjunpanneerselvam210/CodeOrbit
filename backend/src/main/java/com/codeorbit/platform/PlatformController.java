package com.codeorbit.platform;

import com.codeorbit.submission.CodeforcesImport;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/platforms")
public class PlatformController {
    private final PlatformService service;
    private final CodeforcesImport history;
    public PlatformController(PlatformService service, CodeforcesImport history) {
        this.service = service;
        this.history = history;
    }

    @PostMapping("/{id}/import-submissions")
    CodeforcesImport.Result importHistory(@AuthenticationPrincipal Long owner, @PathVariable long id) {
        return history.run(owner, id);
    }

    @PostMapping("/{id}/import-browser-history")
    CodeforcesImport.Result importBrowserHistory(@AuthenticationPrincipal Long owner, @PathVariable long id,
                                                  @Valid @RequestBody CodeforcesImport.BrowserBatch batch) {
        return history.browserBatch(owner, id, batch);
    }

    public record Connect(@NotNull Platform platform, @NotBlank @Size(max=100)
            @Pattern(regexp="(?!\\.{1,2}$)[A-Za-z0-9_.-]+", message="Enter a username, without a URL or spaces.") String username) {}

    public record ProfileCount(@NotBlank @Size(max=100) String username, @NotNull @Min(0) @Max(10000000) Integer total) {}
    @PostMapping("/codeforces/profile-count")
    AccountView updateProfileCount(@AuthenticationPrincipal Long user, @Valid @RequestBody ProfileCount body) {
        return service.updateCodeforcesProfileCount(user, body.username(), body.total());
    }

    @GetMapping
    List<AccountView> list(@AuthenticationPrincipal Long user, @RequestParam(defaultValue="0") int page,
                           @RequestParam(defaultValue="20") int size) { return service.list(user, page, size); }

    @GetMapping("/{id}/hackerrank-badges")
    List<com.codeorbit.platform.adapter.HackerRankAdapter.BadgeProgress> hackerRankBadges(@AuthenticationPrincipal Long user, @PathVariable long id) {
        return service.hackerRankBadgeProgress(user, id);
    }

    @GetMapping("/{id}/hackerrank-challenges")
    com.codeorbit.platform.adapter.HackerRankAdapter.ChallengeHistory hackerRankChallenges(@AuthenticationPrincipal Long user, @PathVariable long id) {
        return service.hackerRankChallengeHistory(user, id);
    }

    @PostMapping("/connect") @ResponseStatus(HttpStatus.CREATED)
    AccountView connect(@AuthenticationPrincipal Long user, @Valid @RequestBody Connect body) {
        return service.connect(user, body.platform(), body.username());
    }

    @PostMapping("/{id}/verify")
    AccountView verify(@AuthenticationPrincipal Long user, @PathVariable long id) { return service.verify(user, id); }

    @PostMapping("/{id}/sync")
    AccountView sync(@AuthenticationPrincipal Long user, @PathVariable long id) { return service.sync(user, id); }

    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void disconnect(@AuthenticationPrincipal Long user, @PathVariable long id) { service.disconnect(user, id); }
}
