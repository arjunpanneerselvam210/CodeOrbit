package com.codeorbit.user;

import com.codeorbit.auth.*;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService users;
    private final AuthService auth;
    private final AvatarService avatars;
    public UserController(UserService users, AuthService auth, AvatarService avatars) {
        this.users = users;
        this.auth = auth;
        this.avatars = avatars;
    }

    @GetMapping("/me")
    ProfileView me(@AuthenticationPrincipal Long id) { return ProfileView.from(users.profile(id)); }

    @PutMapping("/me")
    ProfileView edit(@AuthenticationPrincipal Long id, @Valid @RequestBody Requests.Edit body) {
        return users.edit(id, body);
    }
    @PutMapping("/me/password") @ResponseStatus(HttpStatus.NO_CONTENT)
    void password(@AuthenticationPrincipal Long id, @Valid @RequestBody Requests.ChangePassword body) {
        auth.changePassword(id, body);
    }
    @PostMapping("/me/avatar")
    ProfileView avatar(@AuthenticationPrincipal Long id, @RequestParam("file") MultipartFile file) throws IOException {
        return avatars.upload(id, file);
    }
    @GetMapping("/me/avatar")
    ResponseEntity<FileSystemResource> avatar(@AuthenticationPrincipal Long id) {
        Path path = avatars.current(id);
        MediaType type = MediaTypeFactory.getMediaType(path.getFileName().toString()).orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(type).body(new FileSystemResource(path));
    }
    @GetMapping("/{username}/public")
    void publicProfile() { throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Public profile unavailable"); }
}
