package com.codeorbit.platform;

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
    public PlatformController(PlatformService service) { this.service = service; }

    public record Connect(@NotNull Platform platform, @NotBlank @Size(max=100)
            @Pattern(regexp="(?!\\.{1,2}$)[A-Za-z0-9_.-]+", message="Enter a username, without a URL or spaces.") String username) {}

    @GetMapping
    List<AccountView> list(@AuthenticationPrincipal Long user, @RequestParam(defaultValue="0") int page,
                           @RequestParam(defaultValue="20") int size) { return service.list(user, page, size); }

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
