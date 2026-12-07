package com.codeorbit.user;

public record ProfileView(Long id, String fullName, String username, String email,
                          String timezone, String bio, String githubUrl, String linkedinUrl, String avatarUrl, boolean emailVerified) {
    public static ProfileView from(UserProfile profile) {
        User u = profile.getUser();
        String avatar = profile.getAvatarUrl() == null ? null : "/api/users/me/avatar?v=" + profile.getAvatarUrl();
        return new ProfileView(u.getId(), u.getFullName(), u.getUsername(), u.getEmail(),
                u.getTimezone(), profile.getBio(), profile.getGithubUrl(), profile.getLinkedinUrl(), avatar, u.isEmailVerified());
    }
}
