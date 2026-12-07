package com.codeorbit.platform.adapter;

import com.codeorbit.platform.Platform;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.http.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

public class HackerRankAdapter implements PlatformAdapter {
    private final RestTemplate http;
    public HackerRankAdapter(RestTemplate http) { this.http = http; }
    public PlatformStats fetchStats(String username) {
        return PlatformStats.unavailable(Platform.HACKERRANK.profileUrl(username));
    }
    public record BadgeProgress(String badge, int solved) {}
    public record ChallengeHistory(int distinctChallenges) {}
    public ChallengeHistory challengeHistory(String username) {
        try {
            Set<String> challenges = new HashSet<>(), cursors = new HashSet<>();
            String cursor = null;
            for (int page = 0; page < 25; page++) {
                var builder = UriComponentsBuilder.fromUriString("https://www.hackerrank.com/rest/hackers/{username}/recent_challenges")
                        .queryParam("limit", 100).queryParam("response_version", "v2");
                if (cursor != null) builder.queryParam("cursor", "{cursor}");
                var uri = cursor == null ? builder.buildAndExpand(username).encode().toUri()
                        : builder.buildAndExpand(username, cursor).encode().toUri();
                HttpHeaders headers = new HttpHeaders();
                headers.set(HttpHeaders.USER_AGENT, "Mozilla/5.0 (compatible; CodeOrbit/1.0)");
                headers.setAccept(List.of(MediaType.APPLICATION_JSON));
                JsonNode body = http.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class).getBody();
                if (body == null || !body.path("models").isArray() || body.path("models").size() > 100
                        || !body.path("last_page").isBoolean()) throw progressUnavailable();
                for (JsonNode row : body.path("models")) {
                    JsonNode slug = row.path("ch_slug");
                    if (!slug.isTextual() || !slug.asText().matches("[A-Za-z0-9_-]{1,200}")) throw progressUnavailable();
                    challenges.add(slug.asText().toLowerCase(Locale.ROOT));
                }
                if (body.path("last_page").asBoolean()) return new ChallengeHistory(challenges.size());
                JsonNode next = body.path("cursor");
                if (!next.isTextual() || next.asText().isBlank() || next.asText().length() > 512
                        || !cursors.add(next.asText())) throw progressUnavailable();
                cursor = next.asText();
            }
            throw progressUnavailable();
        } catch (RestClientException e) { throw progressUnavailable(); }
    }
    public List<BadgeProgress> badgeProgress(String username) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set(HttpHeaders.USER_AGENT, "Mozilla/5.0 (compatible; CodeOrbit/1.0)");
            headers.setAccept(List.of(MediaType.APPLICATION_JSON));
            JsonNode body = http.exchange("https://www.hackerrank.com/rest/hackers/{username}/badges",
                    HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class, username).getBody();
            JsonNode rows = body == null ? null : body.path("models");
            if (body == null || !body.path("status").isBoolean() || !body.path("status").asBoolean()
                    || rows == null || !rows.isArray() || rows.size() > 200) throw progressUnavailable();
            List<BadgeProgress> result = new ArrayList<>();
            for (JsonNode row : rows) {
                JsonNode name = row.path("badge_name"), solved = row.path("solved");
                if (!name.isTextual() || name.asText().isBlank() || name.asText().length() > 100
                        || !solved.isIntegralNumber() || !solved.canConvertToInt() || solved.intValue() < 0)
                    throw progressUnavailable();
                result.add(new BadgeProgress(name.asText(), solved.intValue()));
            }
            return List.copyOf(result);
        } catch (RestClientException e) { throw progressUnavailable(); }
    }
    public boolean verifyAccount(String username, String code) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set(HttpHeaders.USER_AGENT, "Mozilla/5.0 (compatible; CodeOrbit/1.0)");
            headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));
            JsonNode body = http.exchange("https://www.hackerrank.com/rest/contests/master/hackers/{username}/profile",
                    HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class, username).getBody();
            JsonNode model = body == null ? null : body.path("model");
            if (model == null || !model.isObject() || !model.path("username").isTextual()
                    || !username.equalsIgnoreCase(model.path("username").asText())) throw unavailable();
            String wanted = code.toLowerCase(Locale.ROOT);
            for (String field : java.util.List.of("short_bio", "name", "personal_first_name", "personal_last_name")) {
                JsonNode value = model.path(field);
                if (value.isTextual() && value.asText().toLowerCase(Locale.ROOT).contains(wanted)) return true;
            }
            return false;
        } catch (RestClientException e) { throw unavailable(); }
    }
    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(BAD_GATEWAY, "HackerRank profile verification is unavailable. Check the username and try again.");
    }
    private static ResponseStatusException progressUnavailable() {
        return new ResponseStatusException(BAD_GATEWAY, "HackerRank badge progress is unavailable. Try again later.");
    }
}
