package com.codeorbit.auth;

import jakarta.validation.constraints.*;

public class Requests {
    public static final String USERNAME = "[a-zA-Z0-9_]{3,20}";
    public static final String PHONE = "^$|^\\+?[0-9][0-9 ()-]{5,23}$";

    public record Register(@NotBlank @Size(max=100) String fullName,
        @NotBlank @Pattern(regexp=USERNAME, message="use 3–20 letters, digits or underscores") String username,
        @NotBlank @Email @Size(max=254) String email,
        @Pattern(regexp=PHONE, message="enter a valid phone number") String phone,
        @NotBlank @Size(min=8, max=72) String password, @NotBlank String confirmPassword) {}
    public record Login(@NotBlank @Email String email, @NotBlank @Size(max=72) String password) {}
    public record Refresh(@NotBlank String refreshToken) {}
    public record Forgot(@Email @NotBlank String email) {}
    public record Reset(@NotBlank String token, @NotBlank @Size(min=8,max=72) String newPassword) {}
    public record ChangePassword(@NotBlank String currentPassword, @NotBlank @Size(min=8,max=72) String newPassword) {}
    public record Edit(@NotBlank @Size(max=100) String fullName,
        @NotBlank @Pattern(regexp=USERNAME, message="use 3–20 letters, digits or underscores") String username,
        @Email @NotBlank @Size(max=254) String email, @Pattern(regexp=PHONE, message="enter a valid phone number") String phone,
        @Size(max=1000) String bio,
        @Size(max=255) @Pattern(regexp="^$|https?://[^\\s]+", message="enter an http or https URL") String githubUrl,
        @Size(max=255) @Pattern(regexp="^$|https?://[^\\s]+", message="enter an http or https URL") String linkedinUrl,
        @NotBlank @Size(max=100) String timezone) {}
}
