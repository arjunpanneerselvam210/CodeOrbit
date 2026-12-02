package com.codeorbit.platform.adapter;

import com.codeorbit.platform.Platform;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

public class LeetCodeAdapter implements PlatformAdapter {
    // This public GraphQL endpoint is unofficial. Its fields and availability can change.
    private static final String QUERY = """
            query Profile($username: String!) {
              matchedUser(username: $username) {
                username profile { aboutMe } submitStats { acSubmissionNum { difficulty count } }
              }
            }
            """;
    private final RestTemplate http;
    public LeetCodeAdapter(RestTemplate http) { this.http = http; }

    public PlatformStats fetchStats(String username) {
        JsonNode user = profile(username);
        String url = Platform.LEETCODE.profileUrl(username);
        Map<String,Integer> counts = new HashMap<>();
        JsonNode entries = user.path("submitStats").path("acSubmissionNum");
        if (entries.isArray()) {
            for (JsonNode item : entries) {
                JsonNode value = item.path("count");
                if (value.isIntegralNumber() && value.canConvertToInt() && value.intValue() >= 0)
                    counts.put(item.path("difficulty").asText(), value.intValue());
            }
        }
        return new PlatformStats(counts.get("Easy"), counts.get("Medium"), counts.get("Hard"), counts.get("All"), null, url);
    }
    public boolean verifyAccount(String username, String code) {
        JsonNode bio = profile(username).path("profile").path("aboutMe");
        if (bio.isMissingNode()) throw unavailable();
        return bio.asText("").contains(code);
    }
    private JsonNode profile(String username) {
        try {
            JsonNode body = http.postForObject("https://leetcode.com/graphql",
                    Map.of("query", QUERY, "variables", Map.of("username", username)), JsonNode.class);
            if (body == null) throw unavailable();
            for (JsonNode error : body.path("errors")) {
                if (error.path("message").asText("").toLowerCase(Locale.ROOT).contains("user does not exist"))
                    throw unknown();
                throw unavailable();
            }
            JsonNode user = body.path("data").path("matchedUser");
            if (user.isNull()) throw unknown();
            if (!user.path("username").isTextual()) throw unavailable();
            return user;
        } catch (RestClientException e) {
            throw unavailable();
        }
    }
    private static ResponseStatusException unknown() { return new ResponseStatusException(BAD_REQUEST, "LeetCode username was not found."); }
    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(BAD_GATEWAY, "LeetCode’s unofficial profile service is unavailable. Try again later.");
    }
}
