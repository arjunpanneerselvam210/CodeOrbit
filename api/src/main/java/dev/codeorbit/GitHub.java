package dev.codeorbit;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.*;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.*;

@Component
class GitHub {
  record Repo(long installation, long id, String name, String branch, String visibility) {}

  record Person(long id, String login, String token) {}

  static class Failure extends RuntimeException {
    final int status;
    final long delay;

    Failure(int status, long delay) {
      super("GitHub request failed");
      this.status = status;
      this.delay = delay;
    }

    boolean retry() {
      return status == 429 || status >= 500;
    }
  }

  private final Environment env;
  private final ObjectMapper json;
  private final HttpClient client =
      HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(4))
          .followRedirects(HttpClient.Redirect.NEVER)
          .build();

  GitHub(Environment env, ObjectMapper json) {
    this.env = env;
    this.json = json;
  }

  String config(String key) {
    return env.getProperty("CODEORBIT_GITHUB_" + key, "");
  }

  boolean enabled() {
    return List.of("CLIENT_ID", "CLIENT_SECRET", "APP_ID", "PRIVATE_KEY", "CALLBACK", "SLUG")
        .stream()
        .allMatch(k -> !config(k).isBlank());
  }

  String installUrl() {
    return "https://github.com/apps/" + enc(config("SLUG")) + "/installations/new";
  }

  static String enc(String s) {
    return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
  }

  String authorize(String state, String verifier) {
    try {
      var digest =
          MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
      return "https://github.com/login/oauth/authorize?client_id="
          + enc(config("CLIENT_ID"))
          + "&redirect_uri="
          + enc(config("CALLBACK"))
          + "&state="
          + enc(state)
          + "&code_challenge_method=S256&code_challenge="
          + Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  JsonNode request(String url, String token, String method, Object body) {
    try {
      var b =
          HttpRequest.newBuilder(URI.create(url))
              .timeout(Duration.ofSeconds(8))
              .header("Accept", "application/json")
              .header("User-Agent", "CodeOrbit");
      if (token != null)
        b.header("Authorization", "Bearer " + token).header("X-GitHub-Api-Version", "2022-11-28");
      if (body != null) b.header("Content-Type", "application/json");
      var res =
          client.send(
              b.method(
                      method,
                      body == null
                          ? HttpRequest.BodyPublishers.noBody()
                          : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                  .build(),
              HttpResponse.BodyHandlers.ofString());
      int status = res.statusCode();
      if (status < 200 || status >= 300) {
        long wait = res.headers().firstValueAsLong("Retry-After").orElse(0);
        if (status == 403
            && (wait > 0
                || res.headers().firstValue("X-RateLimit-Remaining").orElse("").equals("0"))) {
          status = 429;
          wait =
              Math.max(
                  wait,
                  res.headers().firstValueAsLong("X-RateLimit-Reset").orElse(0)
                      - Instant.now().getEpochSecond());
        }
        throw new Failure(status, wait);
      }
      return json.readTree(res.body());
    } catch (Failure e) {
      throw e;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new Failure(503, 30);
    } catch (Exception e) {
      throw new Failure(503, 30);
    }
  }

  private JsonNode api(String path, String token) {
    return request("https://api.github.com" + path, token, "GET", null);
  }

  Person exchange(String code, String verifier) {
    var oauth =
        request(
            "https://github.com/login/oauth/access_token",
            null,
            "POST",
            Map.of(
                "client_id",
                config("CLIENT_ID"),
                "client_secret",
                config("CLIENT_SECRET"),
                "code",
                code,
                "redirect_uri",
                config("CALLBACK"),
                "code_verifier",
                verifier));
    String token = oauth.path("access_token").asText("");
    if (token.isBlank()) throw new Failure(401, 0);
    var user = api("/user", token);
    if (user.path("id").asLong() <= 0) throw new Failure(401, 0);
    return new Person(user.path("id").asLong(), user.path("login").asText(), token);
  }

  private List<JsonNode> pages(String path, String field, String token) {
    List<JsonNode> rows = new ArrayList<>();
    for (int page = 1; page <= 10; page++) {
      var result = api(path + "?per_page=100&page=" + page, token).path(field);
      if (!result.isArray()) throw new Failure(502, 0);
      result.forEach(rows::add);
      if (result.size() < 100) return rows;
    }
    throw new Failure(422, 0);
  }

  private List<Repo> repos(long installation, String token) {
    List<Repo> rows = new ArrayList<>();
    for (var r :
        pages("/user/installations/" + installation + "/repositories", "repositories", token)) {
      if (r.path("archived").asBoolean() || r.path("disabled").asBoolean()) continue;
      rows.add(
          new Repo(
              installation,
              r.path("id").asLong(),
              r.path("full_name").asText(),
              r.path("default_branch").asText(),
              r.path("visibility").asText(r.path("private").asBoolean() ? "private" : "public")));
    }
    return rows;
  }

  List<Repo> choices(String token) {
    List<Repo> all = new ArrayList<>();
    for (var i : pages("/user/installations", "installations", token))
      all.addAll(repos(i.path("id").asLong(), token));
    return all;
  }

  Repo authority(String token, long installation, long repo, String branch) {
    var selected =
        repos(installation, token).stream()
            .filter(r -> r.id == repo)
            .findFirst()
            .orElseThrow(() -> new Failure(403, 0));
    var r = api("/repos/" + selected.name, token);
    if (r.path("id").asLong() != repo || !r.path("permissions").path("push").asBoolean())
      throw new Failure(403, 0);
    api("/repos/" + selected.name + "/branches/" + enc(branch), token);
    return new Repo(installation, repo, selected.name, branch, selected.visibility);
  }

  String installation(Repo r) {
    String jwt;
    try {
      byte[] der = Base64.getDecoder().decode(config("PRIVATE_KEY"));
      var key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
      var now = Instant.now();
      var signed =
          new SignedJWT(
              new JWSHeader(JWSAlgorithm.RS256),
              new JWTClaimsSet.Builder()
                  .issuer(config("APP_ID"))
                  .issueTime(Date.from(now.minusSeconds(60)))
                  .expirationTime(Date.from(now.plusSeconds(480)))
                  .build());
      signed.sign(new RSASSASigner(key));
      jwt = signed.serialize();
    } catch (Exception e) {
      throw new Failure(401, 0);
    }
    var response =
        request(
            "https://api.github.com/app/installations/" + r.installation + "/access_tokens",
            jwt,
            "POST",
            Map.of("repository_ids", List.of(r.id), "permissions", Map.of("contents", "write")));
    if (response.path("token").asText("").isBlank()
        || !"write".equals(response.path("permissions").path("contents").asText()))
      throw new Failure(403, 0);
    return response.path("token").asText();
  }

  String deliver(String token, Repo repo, String path, UUID job, byte[] source) {
    String root = "/repos/" + repo.name;
    String target = root + "/contents/" + path;
    String marker = "CodeOrbit archive " + job;
    JsonNode file;
    try {
      file = api(target + "?ref=" + enc(repo.branch), token);
    } catch (Failure e) {
      if (e.status != 404) throw e;
      file = null;
    }
    if (file != null) {
      if (!"file".equals(file.path("type").asText())
          || !Arrays.equals(
              source, Base64.getMimeDecoder().decode(file.path("content").asText(""))))
        throw new Failure(409, 0);
      var commit =
          api(root + "/commits?per_page=1&sha=" + enc(repo.branch) + "&path=" + enc(path), token)
              .path(0);
      if (!marker.equals(commit.path("commit").path("message").asText())) throw new Failure(409, 0);
      return sha(commit);
    }
    var result =
        request(
            "https://api.github.com" + target,
            token,
            "PUT",
            Map.of(
                "branch",
                repo.branch,
                "message",
                marker,
                "content",
                Base64.getEncoder().encodeToString(source)));
    return sha(result.path("commit"));
  }

  private String sha(JsonNode node) {
    String sha = node.path("sha").asText("");
    if (!sha.matches("[a-f0-9]{40,64}")) throw new Failure(502, 10);
    return sha;
  }
}
