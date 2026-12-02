package com.codeorbit.auth;

import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth = auth; }

    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    AuthService.Session register(@Valid @RequestBody Requests.Register body) { return auth.register(body); }

    @PostMapping("/login")
    AuthService.Session login(@Valid @RequestBody Requests.Login body) { return auth.login(body); }

    @PostMapping("/refresh")
    AuthService.Session refresh(@Valid @RequestBody Requests.Refresh body) { return auth.refresh(body.refreshToken()); }

    @PostMapping("/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout() { /* Signed tokens are discarded by the client. */ }

    @PostMapping("/forgot-password")
    Map<String,String> forgot(@Valid @RequestBody Requests.Forgot body) {
        auth.forgot(body.email());
        return Map.of("message", "If an account exists, a reset link has been created.");
    }

    @PostMapping("/reset-password") @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset(@Valid @RequestBody Requests.Reset body) { auth.reset(body); }
}
