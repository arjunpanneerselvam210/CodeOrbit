package com.codeorbit.streak;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/streaks")
public class StreakController {
    private final StreakService service;
    public StreakController(StreakService service) { this.service = service; }
    @GetMapping public StreakService.Result get(@AuthenticationPrincipal Long user) { return service.recalculate(user); }
}
