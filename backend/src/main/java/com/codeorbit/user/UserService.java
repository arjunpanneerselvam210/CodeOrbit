package com.codeorbit.user;

import com.codeorbit.auth.Requests;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;
import java.time.*;
import java.util.Locale;

@Service
@Transactional
public class UserService {
    private final UserRepository users;
    private final ProfileRepository profiles;
    public UserService(UserRepository users, ProfileRepository profiles) {
        this.users = users;
        this.profiles = profiles;
    }
    public UserProfile create(Requests.Register data, String passwordHash) {
        User user = new User();
        identity(user, data.fullName(), data.username(), data.email(), data.phone());
        user.setPasswordHash(passwordHash);
        users.save(user);
        UserProfile profile = new UserProfile();
        profile.setUser(user);
        return profiles.save(profile);
    }
    public UserProfile profile(long id) { return profiles.findByUserId(id); }

    public ProfileView edit(long id, Requests.Edit data) {
        try { ZoneId.of(data.timezone()); }
        catch (DateTimeException e) { throw new ResponseStatusException(BAD_REQUEST, "timezone: unknown timezone"); }
        UserProfile profile = profile(id);
        User user = profile.getUser();
        identity(user, data.fullName(), data.username(), data.email(), data.phone());
        user.setTimezone(data.timezone());
        profile.setBio(data.bio());
        profile.setGithubUrl(data.githubUrl());
        profile.setLinkedinUrl(data.linkedinUrl());
        return ProfileView.from(profile);
    }
    private void identity(User user, String name, String username, String email, String phone) {
        Long otherThan = user.getId() == null ? -1L : user.getId();
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailAndIdNot(normalized, otherThan))
            throw new ResponseStatusException(CONFLICT, "email: already in use");
        if (users.existsByUsernameAndIdNot(username, otherThan))
            throw new ResponseStatusException(CONFLICT, "username: already in use");
        user.setFullName(name.trim());
        user.setUsername(username);
        user.setEmail(normalized);
        user.setPhone(phone == null || phone.isBlank() ? null : phone.trim());
    }
}
