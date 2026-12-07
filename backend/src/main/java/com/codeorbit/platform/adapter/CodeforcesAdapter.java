package com.codeorbit.platform.adapter;

import com.codeorbit.platform.Platform;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

public class CodeforcesAdapter implements PlatformAdapter {
    private static final String API = "https://codeforces.com/api/";
    private final RestTemplate http;
    public CodeforcesAdapter(RestTemplate http) { this.http = http; }

    public PlatformStats fetchStats(String username) {
        JsonNode user = profile(username);
        String handle = user.path("handle").asText();
        JsonNode submissions = result("user.status?handle={user}", handle);
        return counts(submissions, Platform.CODEFORCES.profileUrl(handle));
    }

    public JsonNode publicSubmissions(String username) {
        // The importer processes at most 10,000 entries. Fetch one extra to
        // report truncation without downloading an account's entire history.
        return result("user.status?handle={user}&from=1&count=10001", username);
    }

    static PlatformStats counts(JsonNode submissions, String url) {
        Set<String> attempted = new HashSet<>();
        Set<String> solved = new HashSet<>();
        for (JsonNode row : submissions) {
            JsonNode problem = row.path("problem");
            String contest = problem.path("contestId").asText(problem.path("problemsetName").asText(""));
            String index = problem.path("index").asText("");
            if (contest.isBlank() || index.isBlank()) throw unavailable();
            String key = contest + "/" + index;
            attempted.add(key);
            if ("OK".equals(row.path("verdict").asText())) solved.add(key);
        }
        return new PlatformStats(null, null, null, solved.size(), attempted.size(), url);
    }

    public boolean verifyAccount(String username, String code) {
        JsonNode user = profile(username);
        return user.path("firstName").asText("").contains(code) || user.path("organization").asText("").contains(code);
    }

    private JsonNode profile(String username) {
        JsonNode user = result("user.info?handles={user}", username).path(0);
        if (!user.path("handle").isTextual() || user.path("handle").asText().isBlank()) throw unavailable();
        return user;
    }

    private JsonNode result(String method, String username) {
        try {
            JsonNode body = http.getForObject(API + method, JsonNode.class, username);
            if (body != null && "OK".equals(body.path("status").asText()) && body.path("result").isArray())
                return body.get("result");
            if (body != null && missing(body.path("comment").asText())) throw unknown();
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 400 && missing(e.getResponseBodyAsString())) throw unknown();
        } catch (RestClientException e) {
            throw unavailable();
        }
        throw unavailable();
    }
    private static boolean missing(String text) { return text.contains("not found"); }
    private static ResponseStatusException unknown() { return new ResponseStatusException(BAD_REQUEST, "Codeforces username was not found."); }
    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(BAD_GATEWAY, "Codeforces data is unavailable. Try again later.");
    }
}
