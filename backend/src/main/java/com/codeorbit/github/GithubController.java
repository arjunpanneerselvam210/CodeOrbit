package com.codeorbit.github;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/github")
public class GithubController {
    private final GithubAccountService accounts;
    private final GithubSyncService sync;
    private final String frontend;
    public GithubController(GithubAccountService accounts, GithubSyncService sync, @Value("${app.frontend-url}") String frontend) {
        this.accounts=accounts;this.sync=sync;this.frontend=frontend;
    }
    public record Settings(@NotNull Boolean autoSync) {}
    public record SelectRepository(@Size(max=100) String owner, @NotBlank @Size(max=100) String name,
                                   boolean create, boolean privateRepo) {}
    public record SyncRequest(GithubSyncService.Action conflictAction) {}
    @GetMapping("/connect")
    Map<String,String> connect(@AuthenticationPrincipal Long user,@RequestParam(defaultValue="false") boolean privateRepositories) { return accounts.connect(user,privateRepositories); }
    @GetMapping("/callback")
    ResponseEntity<Void> callback(@RequestParam(required=false) String code,@RequestParam(required=false) String state,
                                  @RequestParam(required=false) String error) {
        if (error != null || code == null || state == null)
            return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(frontend+"/github?error=authorization" )).build();
        try {
            accounts.callback(code,state);
            return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(frontend+"/github?connected=1")).build();
        } catch (org.springframework.web.server.ResponseStatusException | org.springframework.web.client.RestClientException e) {
            return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(frontend+"/github?error=connection")).build();
        }
    }
    @GetMapping("/status")
    Map<String,Object> status(@AuthenticationPrincipal Long user) { return accounts.status(user); }
    @PutMapping("/settings")
    Map<String,Object> settings(@AuthenticationPrincipal Long user,@Valid @RequestBody Settings settings) {
        accounts.settings(user,settings.autoSync());return accounts.status(user);
    }
    @DeleteMapping("/disconnect") @ResponseStatus(HttpStatus.NO_CONTENT)
    void disconnect(@AuthenticationPrincipal Long user) { accounts.disconnect(user); }
    @GetMapping("/repositories")
    List<GithubAccountService.RepoView> repositories(@AuthenticationPrincipal Long user) { return accounts.list(user); }
    @PostMapping("/repository")
    GithubAccountService.RepoView repository(@AuthenticationPrincipal Long user,@Valid @RequestBody SelectRepository body) {
        return accounts.select(user,body.owner(),body.name(),body.create(),body.privateRepo());
    }
    @PostMapping("/sync/{submissionId}")
    GithubSyncService.SyncView sync(@AuthenticationPrincipal Long user,@PathVariable long submissionId,
                                    @RequestBody(required=false) SyncRequest request) {
        return sync.sync(user,submissionId,request==null?null:request.conflictAction(),false);
    }
    @PostMapping("/sync/{id}/retry")
    GithubSyncService.SyncView retry(@AuthenticationPrincipal Long user,@PathVariable long id) { return sync.retry(user,id); }
    @GetMapping("/summary")
    GithubSyncService.Summary summary(@AuthenticationPrincipal Long user) { return sync.summary(user); }
    @GetMapping("/sync-history")
    GithubSyncService.HistoryPage history(@AuthenticationPrincipal Long user,@RequestParam(defaultValue="0") int page,
                                          @RequestParam(defaultValue="20") int size) { return sync.history(user,page,size); }
}
