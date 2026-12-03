package com.codeorbit.submission;

import com.codeorbit.platform.*;
import com.codeorbit.platform.adapter.PlatformAdapterFactory;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Validator;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@Service
public class CodeforcesImport {
    private static final Map<String,String> TAGS = Map.ofEntries(
            Map.entry("dp","Dynamic Programming"), Map.entry("greedy","Greedy"),
            Map.entry("binary search","Binary Search"), Map.entry("graphs","Graphs"),
            Map.entry("dfs and similar","Graphs"), Map.entry("sortings","Sorting"),
            Map.entry("strings","Strings"), Map.entry("two pointers","Two Pointers"),
            Map.entry("hashing","Hashing"), Map.entry("trees","Trees"));
    private final PlatformService platforms;
    private final PlatformAdapterFactory adapters;
    private final SubmissionService submissions;
    private final Validator validator;
    public CodeforcesImport(PlatformService platforms, PlatformAdapterFactory adapters, SubmissionService submissions, Validator validator) {
        this.platforms = platforms;
        this.adapters = adapters;
        this.submissions = submissions;
        this.validator = validator;
    }

    public record Result(int imported, int duplicates, int skipped) {}
    public Result run(long owner, long account) {
        String username = platforms.beginHistoryImport(owner, account);
        var rows = adapters.codeforces().recentSubmissions(username);
        int imported = 0, duplicates = 0, skipped = 0;
        for (JsonNode row : rows) {
            String verdict = row.path("verdict").asText("");
            if (verdict.isBlank() || verdict.equals("TESTING")) {
                skipped++;
                continue;
            }
            var input = map(row);
            if (!validator.validate(input).isEmpty()) throw unexpected();
            if (submissions.importCodeforces(owner, account, input).duplicate()) duplicates++;
            else imported++;
        }
        return new Result(imported, duplicates, skipped);
    }
    static Verdict verdict(String value) {
        return switch (value) {
            case "OK" -> Verdict.ACCEPTED;
            case "WRONG_ANSWER" -> Verdict.WRONG_ANSWER;
            case "TIME_LIMIT_EXCEEDED" -> Verdict.TIME_LIMIT;
            case "RUNTIME_ERROR" -> Verdict.RUNTIME_ERROR;
            case "COMPILATION_ERROR" -> Verdict.COMPILE_ERROR;
            default -> Verdict.OTHER;
        };
    }
    static SubmissionInput map(JsonNode row) {
        JsonNode problem = row.path("problem");
        String contest = problem.path("contestId").asText("");
        String index = problem.path("index").asText("");
        String set = problem.path("problemsetName").asText("");
        if (index.isBlank() || (contest.isBlank() && set.isBlank()) || !row.path("id").isIntegralNumber()
                || !row.path("creationTimeSeconds").isIntegralNumber()) throw unexpected();
        String id = contest.isBlank() ? set + "/" + index : contest + index;
        String path = contest.isBlank() ? "/problemsets/"+set+"/problem/99999/"+index
                : (problem.path("contestId").asLong() >= 100000 ? "/gym/" : "/contest/")+contest+"/problem/"+index;
        Set<String> topics = new LinkedHashSet<>();
        for (JsonNode tag : problem.path("tags")) {
            String topic = TAGS.get(tag.asText());
            if (topic != null) topics.add(topic);
        }
        return new SubmissionInput(Platform.CODEFORCES, id, problem.path("name").asText(""), null,
                "https://codeforces.com"+path, List.copyOf(topics), row.path("programmingLanguage").asText(""),
                verdict(row.path("verdict").asText()), null, null, row.path("id").asText(),
                Instant.ofEpochSecond(row.path("creationTimeSeconds").longValue()));
    }
    private static ResponseStatusException unexpected() {
        return new ResponseStatusException(BAD_GATEWAY, "Codeforces returned an incomplete submission. Previously imported entries are retained.");
    }
}
