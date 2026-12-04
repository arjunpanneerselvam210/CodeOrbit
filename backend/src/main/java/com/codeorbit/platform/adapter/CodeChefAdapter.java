package com.codeorbit.platform.adapter;

import com.codeorbit.platform.Platform;
import org.jsoup.Jsoup;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.regex.Pattern;
import java.util.Locale;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

public class CodeChefAdapter implements PlatformAdapter {
    private static final Pattern TOTAL = Pattern.compile("^Total Problems Solved:\\s*([0-9]+)$", Pattern.CASE_INSENSITIVE);
    private final RestTemplate http;
    public CodeChefAdapter(RestTemplate http) { this.http = http; }
    public PlatformStats fetchStats(String username) {
        String url = Platform.CODECHEF.profileUrl(username);
        try {
            var document = profile(username);
            for (var heading : document.select("section.problems-solved h3")) {
                var match = TOTAL.matcher(heading.text());
                if (match.matches()) {
                    try {
                        int total = Integer.parseInt(match.group(1));
                        return new PlatformStats(null, null, null, total, null, url);
                    } catch (NumberFormatException e) { throw unavailable(); }
                }
            }
            throw unavailable();
        } catch (RestClientException e) { throw unavailable(); }
    }
    public boolean verifyAccount(String username, String code) {
        var name = profile(username).selectFirst(".user-details-container header h1");
        if (name == null) throw unavailable();
        return name.text().toLowerCase(Locale.ROOT).contains(code.toLowerCase(Locale.ROOT));
    }
    private org.jsoup.nodes.Document profile(String username) {
        try {
            String html = http.getForObject("https://www.codechef.com/users/{username}", String.class, username);
            if (html == null) throw unavailable();
            return Jsoup.parse(html);
        } catch (RestClientException e) { throw unavailable(); }
    }
    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(BAD_GATEWAY, "CodeChef profile statistics are unavailable. Check the username and try again.");
    }
}
