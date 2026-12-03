package com.codeorbit.submission;

import com.codeorbit.platform.Platform;
import com.codeorbit.problem.Difficulty;
import java.time.Instant;

public record SubmissionRow(long id, Platform platform, String platformProblemId, String title,
        String problemUrl, Difficulty difficulty, String language, Verdict status, String approachNote,
        String externalSubmissionId, Instant submittedAt) {
    static SubmissionRow from(Submission s) {
        var p = s.getProblem();
        return new SubmissionRow(s.getId(), s.getPlatform(), p.getPlatformProblemId(), p.getTitle(),
                p.getProblemUrl(), p.getDifficulty(), s.getLanguage(), s.getStatus(), s.getApproachNote(),
                s.getExternalSubmissionId(), s.getSubmittedAt());
    }
}
