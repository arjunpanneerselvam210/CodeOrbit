package com.codeorbit.auth;

import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final com.codeorbit.security.RateLimitStore rateLimits;
    private final boolean rateLimitsEnabled;
    private final EmailVerificationService verification;
    private final String frontendOrigin;
    private final String additionalOrigin;
    public AuthController(AuthService auth, com.codeorbit.security.RateLimitStore rateLimits,
                          @org.springframework.beans.factory.annotation.Value("${app.rate-limits.enabled:true}") boolean rateLimitsEnabled, EmailVerificationService verification,
                          @org.springframework.beans.factory.annotation.Value("${app.frontend-url}") String frontendOrigin,
                          @org.springframework.beans.factory.annotation.Value("${app.additional-frontend-origin:}") String additionalOrigin) {
        this.auth = auth; this.rateLimits = rateLimits; this.rateLimitsEnabled = rateLimitsEnabled; this.verification=verification; this.frontendOrigin=frontendOrigin; this.additionalOrigin=additionalOrigin;
    }

    private void limit(String category, String email, int count, long seconds) {
        if (!rateLimitsEnabled) return;
        String key = JwtUtil.hash(email.trim().toLowerCase(java.util.Locale.ROOT));
        long retry = rateLimits.consume("account:" + category + ":" + key, count, seconds);
        if (retry > 0) throw new com.codeorbit.security.RateLimitExceeded(retry);
    }

    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    AuthService.Session register(@Valid @RequestBody Requests.Register body) { return auth.register(body); }

    @PostMapping("/login")
    AuthService.Session login(@Valid @RequestBody Requests.Login body) { limit("login", body.email(), 5, 60); return auth.login(body); }

    public record WebSession(String accessToken, com.codeorbit.user.ProfileView user) {}
    private void checkOrigin(jakarta.servlet.http.HttpServletRequest request) {
        String origin=request.getHeader("Origin");
        if (origin == null || !(origin.equals(frontendOrigin) || (!additionalOrigin.isBlank() && origin.equals(additionalOrigin))))
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid request origin");
    }
    private void cookie(jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response, String token, long seconds) {
        boolean secure=request.getHeader("Origin").toLowerCase(java.util.Locale.ROOT).startsWith("https://");
        response.addHeader("Set-Cookie",org.springframework.http.ResponseCookie.from("codeorbit_refresh",token)
                .httpOnly(true).secure(secure).sameSite("Strict").path("/api/auth").maxAge(seconds).build().toString());
    }
    private WebSession webSession(AuthService.Session session, jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
        cookie(request,response,session.refreshToken(),7*24*60*60);
        return new WebSession(session.accessToken(),session.user());
    }
    @PostMapping("/web/register") @ResponseStatus(HttpStatus.CREATED)
    WebSession webRegister(@Valid @RequestBody Requests.Register body, jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
        checkOrigin(request); return webSession(auth.register(body),request,response);
    }
    @PostMapping("/web/login")
    WebSession webLogin(@Valid @RequestBody Requests.Login body, jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
        checkOrigin(request); limit("login",body.email(),5,60); return webSession(auth.login(body),request,response);
    }
    @PostMapping("/web/refresh")
    WebSession webRefresh(@CookieValue(name="codeorbit_refresh",required=false) String token, jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
        checkOrigin(request);
        if (token==null || token.isBlank()) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED,"Please sign in");
        return webSession(auth.refresh(token),request,response);
    }
    @PostMapping("/web/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
    void webLogout(@CookieValue(name="codeorbit_refresh",required=false) String token, jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
        checkOrigin(request); cookie(request,response,"",0);
        if (token!=null && !token.isBlank()) auth.logout(token);
    }

    @PostMapping("/refresh")
    AuthService.Session refresh(@Valid @RequestBody Requests.Refresh body) { return auth.refresh(body.refreshToken()); }

    @PostMapping("/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody Requests.Refresh body) { auth.logout(body.refreshToken()); }

    @PostMapping("/logout-everywhere") @ResponseStatus(HttpStatus.NO_CONTENT)
    void logoutEverywhere(@org.springframework.security.core.annotation.AuthenticationPrincipal Long userId) {
        if (userId == null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please sign in");
        auth.logoutEverywhere(userId);
    }
    @PostMapping("/verify-email") @ResponseStatus(HttpStatus.NO_CONTENT)
    void verifyEmail(@Valid @RequestBody Requests.VerifyEmail body){verification.verify(body.token());}
    @PostMapping("/resend-verification") @ResponseStatus(HttpStatus.NO_CONTENT)
    void resend(@org.springframework.security.core.annotation.AuthenticationPrincipal Long userId){
        if(userId==null)throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED,"Please sign in");
        if(rateLimitsEnabled){long retry=rateLimits.consume("verify-email:"+userId,3,3600);if(retry>0)throw new com.codeorbit.security.RateLimitExceeded(retry);}
        verification.issue(userId);
    }

    @PostMapping("/forgot-password")
    Map<String,String> forgot(@Valid @RequestBody Requests.Forgot body) {
        limit("forgot", body.email(), 3, 3600);
        auth.forgot(body.email());
        return Map.of("message", "If an account exists, you will receive a password reset link by email.");
    }

    @PostMapping("/reset-password") @ResponseStatus(HttpStatus.NO_CONTENT)
    void reset(@Valid @RequestBody Requests.Reset body) { auth.reset(body); }
}
