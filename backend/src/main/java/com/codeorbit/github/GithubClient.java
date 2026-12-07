package com.codeorbit.github;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class GithubClient {
    private final RestTemplate http;
    public GithubClient(RestTemplate http) { this.http = http; }

    public JsonNode exchangeCode(String clientId, String secret, String code, String redirect) {
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        return http.postForObject("https://github.com/login/oauth/access_token",
                new HttpEntity<>(Map.of("client_id",clientId,"client_secret",secret,"code",code,"redirect_uri",redirect),headers), JsonNode.class);
    }
    public JsonNode get(String token, String path) {
        return request(token, HttpMethod.GET, path, null);
    }
    public JsonNode post(String token, String path, Object body) {
        return request(token, HttpMethod.POST, path, body);
    }
    public void revokeGrant(String clientId, String secret, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth(clientId, secret);
        headers.setAccept(List.of(MediaType.parseMediaType("application/vnd.github+json")));
        headers.set("X-GitHub-Api-Version", "2022-11-28");
        http.exchange(java.net.URI.create("https://api.github.com/applications/" + segment(clientId) + "/grant"),
                HttpMethod.DELETE, new HttpEntity<>(Map.of("access_token", token), headers), Void.class);
    }
    public JsonNode put(String token, String path, Object body) {
        return request(token, HttpMethod.PUT, path, body);
    }
    public JsonNode contents(String token, String owner, String repo, String path, String branch) {
        String target = contentPath(owner, repo, path) + "?ref=" + segment(branch);
        try { return get(token, target); }
        catch (HttpClientErrorException.NotFound e) { return null; }
    }
    public JsonNode putContents(String token, String owner, String repo, String path, String branch,
                                String message, String content, String sha) {
        Map<String,Object> body = new HashMap<>();
        body.put("message", message);
        body.put("branch", branch);
        body.put("content", Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8)));
        if (sha != null) body.put("sha", sha);
        return put(token, contentPath(owner,repo,path),body);
    }
    public static String decode(JsonNode file) {
        return new String(Base64.getMimeDecoder().decode(file.path("content").asText()), StandardCharsets.UTF_8);
    }
    private String contentPath(String owner, String repo, String path) {
        StringJoiner result = new StringJoiner("/");
        for (String part : path.split("/")) result.add(segment(part));
        return "/repos/"+segment(owner)+"/"+segment(repo)+"/contents/"+result;
    }
    private static String segment(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+","%20");
    }
    private JsonNode request(String token, HttpMethod method, String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setAccept(List.of(MediaType.parseMediaType("application/vnd.github+json")));
        headers.set("X-GitHub-Api-Version","2022-11-28");
        return http.exchange(java.net.URI.create("https://api.github.com"+path), method,
                new HttpEntity<>(body,headers),JsonNode.class).getBody();
    }
}
