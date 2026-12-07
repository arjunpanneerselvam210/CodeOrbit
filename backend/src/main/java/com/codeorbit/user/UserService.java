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
    private final jakarta.persistence.EntityManager db;
    private final com.codeorbit.activity.ActivityTimezoneService timezones;
    private final com.codeorbit.auth.EmailVerificationService verification;
    public UserService(UserRepository users, ProfileRepository profiles, jakarta.persistence.EntityManager db, com.codeorbit.activity.ActivityTimezoneService timezones, com.codeorbit.auth.EmailVerificationService verification) {
        this.users = users;
        this.profiles = profiles;
        this.db = db;
        this.timezones = timezones;
        this.verification = verification;
    }
    public UserProfile create(Requests.Register data, String passwordHash) {
        User user = new User();
        identity(user, data.fullName(), data.username(), data.email());
        user.setPasswordHash(passwordHash);
        users.save(user);
        var reminders = new com.codeorbit.notification.ReminderSettings();
        reminders.setUser(user);
        db.persist(reminders);
        var privacy = new com.codeorbit.social.ProfilePrivacy();
        privacy.setUser(user);
        privacy.setSearchable(false);
        db.persist(privacy);
        UserProfile profile = new UserProfile();
        profile.setUser(user);
        return profiles.save(profile);
    }
    public UserProfile profile(long id) { return profiles.findByUserId(id); }

    public ProfileView edit(long id, Requests.Edit data) {
        if (!com.codeorbit.social.ProfileLinkValidator.valid(data.githubUrl(), java.util.Set.of("github.com")))
            throw new ResponseStatusException(BAD_REQUEST, "githubUrl: use an HTTPS GitHub URL");
        if (!com.codeorbit.social.ProfileLinkValidator.valid(data.linkedinUrl(), java.util.Set.of("linkedin.com")))
            throw new ResponseStatusException(BAD_REQUEST, "linkedinUrl: use an HTTPS LinkedIn URL");
        try { ZoneId.of(data.timezone()); }
        catch (DateTimeException e) { throw new ResponseStatusException(BAD_REQUEST, "timezone: unknown timezone"); }
        User user = timezones.change(id, data.timezone());
        UserProfile profile = profile(id);
        boolean changed = !user.getEmail().equalsIgnoreCase(data.email().trim());
        identity(user, data.fullName(), data.username(), data.email());
        if (changed) {
            user.setEmailVerified(false);
            db.createQuery("update EmailVerificationToken t set t.used=true where t.user.id=:id and t.used=false").setParameter("id",id).executeUpdate();
            db.createQuery("update PasswordResetToken t set t.used=true where t.user.id=:id and t.used=false").setParameter("id",id).executeUpdate();
            var privacy = db.createQuery("from ProfilePrivacy p where p.user.id=:id", com.codeorbit.social.ProfilePrivacy.class).setParameter("id",id).getSingleResult();
            privacy.setSearchable(false);
            verification.issue(id);
        }
        profile.setBio(data.bio());
        profile.setGithubUrl(data.githubUrl());
        profile.setLinkedinUrl(data.linkedinUrl());
        return ProfileView.from(profile);
    }
    private void identity(User user, String name, String username, String email) {
        Long otherThan = user.getId() == null ? -1L : user.getId();
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailAndIdNot(normalized, otherThan))
            throw new ResponseStatusException(CONFLICT, "email: already in use");
        if (java.util.Set.of("me", "admin", "api", "search", "login", "register", "settings", "support", "root")
                .contains(username.toLowerCase(Locale.ROOT)) && (user.getUsername() == null || !user.getUsername().equalsIgnoreCase(username)))
            throw new ResponseStatusException(BAD_REQUEST, "username: this name is reserved");
        if (users.existsByUsernameIgnoreCaseAndIdNot(username, otherThan))
            throw new ResponseStatusException(CONFLICT, "username: already in use");
        user.setFullName(name.trim());
        user.setUsername(username);
        user.setEmail(normalized);
    }
}
