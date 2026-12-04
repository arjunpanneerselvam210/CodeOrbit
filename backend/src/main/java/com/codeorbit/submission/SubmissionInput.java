package com.codeorbit.submission;

import com.codeorbit.platform.Platform;
import com.codeorbit.problem.Difficulty;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnore;

public record SubmissionInput(@NotNull Platform platform,
        @NotBlank @Size(max=255) String platformProblemId, @NotBlank @Size(max=255) String title,
        Difficulty difficulty, @NotBlank @Size(max=2048) String problemUrl,
        @Size(max=50) List<@NotBlank @Size(max=100) String> topics,
        @NotBlank @Size(max=100) String language, @NotNull Verdict status,
        @Size(max=1000000) String sourceCode, @Size(max=10000) String approachNote,
        @NotBlank @Size(max=255) String externalSubmissionId, @PastOrPresent Instant submittedAt,
        com.codeorbit.github.GithubSyncService.Action conflictAction, Boolean skipAutoSync) {
    public SubmissionInput(Platform platform, String platformProblemId, String title, Difficulty difficulty,
            String problemUrl, List<String> topics, String language, Verdict status, String sourceCode,
            String approachNote, String externalSubmissionId, Instant submittedAt) {
        this(platform, platformProblemId, title, difficulty, problemUrl, topics, language, status, sourceCode,
                approachNote, externalSubmissionId, submittedAt, null, null);
    }
    // PostgreSQL text columns cannot store a NUL character.
    @JsonIgnore
    @AssertTrue(message="Text fields cannot contain a NUL character")
    public boolean isValidText() {
        return java.util.stream.Stream.of(platformProblemId, title, problemUrl, language, sourceCode,
                        approachNote, externalSubmissionId).noneMatch(value -> value != null && value.indexOf(0) >= 0)
                && (topics == null || topics.stream().noneMatch(value -> value != null && value.indexOf(0) >= 0));
    }

    @JsonIgnore
    @AssertTrue(message="problemUrl must be an absolute HTTP or HTTPS link")
    public boolean isValidProblemUrl() {
        if (problemUrl == null) return false;
        try {
            URI uri = URI.create(problemUrl);
            return uri.getHost() != null && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
