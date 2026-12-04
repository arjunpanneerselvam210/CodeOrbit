package com.codeorbit.platform.adapter;

import com.codeorbit.platform.Platform;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

public class GfgAdapter implements PlatformAdapter {
    private final RestTemplate http;
    public GfgAdapter(RestTemplate http) { this.http = http; }
    public PlatformStats fetchStats(String username) {
        try {
            JsonNode response = http.getForObject("https://authapi.geeksforgeeks.org/api-get/user-profile-info/?handle={handle}&article_count=false&redirect=true", JsonNode.class, username);
            JsonNode count = response == null ? null : response.path("data").path("total_problems_solved");
            if (count == null || !count.isIntegralNumber() || !count.canConvertToInt() || count.intValue() < 0)
                throw unavailable();
            Integer[] difficulty = difficulty(username, count.intValue());
            return new PlatformStats(difficulty[0], difficulty[1], difficulty[2], count.intValue(), null, Platform.GFG.profileUrl(username));
        } catch (RestClientException e) { throw unavailable(); }
    }
    private Integer[] difficulty(String username, int total) {
        Integer[] missing = {null, null, null};
        try {
            JsonNode response = http.postForObject("https://practiceapi.geeksforgeeks.org/api/v1/user/problems/submissions/",
                    Map.of("handle", username, "requestType", "", "year", "", "month", ""), JsonNode.class);
            if (response == null || !"success".equals(response.path("status").asText())) return missing;
            JsonNode groups = response.path("result");
            if (!groups.isObject()) return missing;
            int sum = 0;
            var names = groups.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                if (!Set.of("School", "Basic", "Easy", "Medium", "Hard").contains(name) || !groups.path(name).isObject()) return missing;
                sum += groups.path(name).size();
            }
            if (sum != total) return missing;
            return new Integer[]{groups.path("Easy").size(), groups.path("Medium").size(), groups.path("Hard").size()};
        } catch (RestClientException e) { return missing; }
    }
    public boolean verifyAccount(String username, String code) {
        try {
            JsonNode response = http.getForObject("https://authapi.geeksforgeeks.org/api-get/user-profile-info/?handle={handle}&article_count=false&redirect=true", JsonNode.class, username);
            JsonNode name = response == null ? null : response.path("data").path("name");
            if (name == null || !name.isTextual()) throw unavailable();
            return name.asText().toLowerCase(Locale.ROOT).contains(code.toLowerCase(Locale.ROOT));
        } catch (RestClientException e) { throw unavailable(); }
    }
    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(BAD_GATEWAY, "GeeksforGeeks profile statistics are unavailable. Check the username and try again.");
    }
}
