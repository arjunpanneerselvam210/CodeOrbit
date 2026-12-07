package com.codeorbit.github;

import com.codeorbit.auth.JwtUtil;
import com.codeorbit.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import static org.springframework.http.HttpStatus.*;

@Service
public class GithubAccountService {
    private final GithubStore accounts;
    private final RepositoryStore repositories;
    private final OAuthStateStore states;
    private final UserRepository users;
    private final GithubClient github;
    private final String clientId, clientSecret, callback, key;
    public GithubAccountService(GithubStore accounts, RepositoryStore repositories, OAuthStateStore states,
            UserRepository users, GithubClient github,
            @Value("${app.github-client-id:}") String clientId, @Value("${app.github-client-secret:}") String clientSecret,
            @Value("${app.github-callback-url:http://localhost:8080/api/github/callback}") String callback, @Value("${app.github-encryption-key:}") String key) {
        this.accounts=accounts; this.repositories=repositories; this.states=states; this.users=users;
        this.github=github; this.clientId=clientId; this.clientSecret=clientSecret;
        this.callback=callback; this.key=key;
    }
    @Transactional
    public Map<String,String> connect(long userId) {
        return connect(userId, false);
    }
    @Transactional
    public Map<String,String> connect(long userId, boolean privateRepositories) {
        encryption();
        if (clientId.isBlank() || clientSecret.isBlank()) throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Configure the GitHub OAuth App first.");
        var user=users.lockById(userId).orElseThrow();
        byte[] bytes = new byte[32]; new SecureRandom().nextBytes(bytes);
        String state=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var row=new GithubOAuthState(); row.setUser(user); row.setStateHash(JwtUtil.hash(state));
        row.setPrivateRepositories(privateRepositories);
        row.setExpiresAt(Instant.now().plus(Duration.ofMinutes(10))); states.save(row);
        String url=UriComponentsBuilder.fromUriString("https://github.com/login/oauth/authorize")
                .queryParam("client_id",clientId).queryParam("redirect_uri",callback)
                .queryParam("scope",privateRepositories ? "repo" : "public_repo").queryParam("state",state).build().encode().toUriString();
        return Map.of("url",url);
    }
    @Transactional
    public void callback(String code, String state) {
        if (state == null || !state.matches("[A-Za-z0-9_-]{43}"))
            throw new ResponseStatusException(BAD_REQUEST,"GitHub authorization expired or is invalid.");
        String hash=JwtUtil.hash(state);
        long userId=states.ownerOf(hash).orElseThrow(()->new ResponseStatusException(BAD_REQUEST,"GitHub authorization expired or is invalid."));
        var user=users.lockById(userId).orElseThrow(()->new ResponseStatusException(BAD_REQUEST,"GitHub authorization expired or is invalid."));
        var row=states.findByStateHash(hash)
                .filter(s->!s.isUsed() && s.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(()->new ResponseStatusException(BAD_REQUEST,"GitHub authorization expired or was already used."));
        row.setUsed(true);
        JsonNode response=github.exchangeCode(clientId,clientSecret,code,callback);
        String token=response == null ? "" : response.path("access_token").asText("");
        if (token.isBlank()) throw new ResponseStatusException(BAD_GATEWAY,"GitHub authorization failed.");
        JsonNode profile=github.get(token,"/user");
        String login=profile.path("login").asText("");
        if (login.isBlank()) throw new ResponseStatusException(BAD_GATEWAY,"GitHub did not return an account name.");
        var account=accounts.findByUserId(user.getId()).orElseGet(GithubAccount::new);
        if (account.getId()!=null && !login.equals(account.getGithubUsername())) {
            for (var repo : repositories.findByGithubAccountId(account.getId())) {
                repo.setGithubAccount(null);
                repo.setSelected(false);
            }
            repositories.flush();
        }
        account.setUser(user); account.setGithubUsername(login); account.setEncryptedAccessToken(encryption().encrypt(token));
        account.setConnectedAt(Instant.now()); accounts.saveAndFlush(account);
        if (repositories.findByGithubAccountIdAndSelectedTrue(account.getId()).isEmpty()) {
            try {
                select(user.getId(), login, "CodeOrbit", false, row.isPrivateRepositories());
            } catch (org.springframework.web.client.HttpClientErrorException.NotFound e) {
                select(user.getId(), null, "CodeOrbit", true, row.isPrivateRepositories());
            }
        }
    }
    @Transactional(readOnly=true)
    public Map<String,Object> status(long userId) {
        var found=accounts.findByUserId(userId);
        if (found.isEmpty() || found.get().getEncryptedAccessToken().isBlank()) return Map.of("connected",false);
        var a=found.get();
        var result=new HashMap<String,Object>();
        result.put("connected",true); result.put("username",a.getGithubUsername()); result.put("autoSync",a.isAutoSync());
        repositories.findByGithubAccountIdAndSelectedTrue(a.getId()).ifPresent(r->result.put("repository",view(r)));
        return result;
    }
    @Transactional
    public void settings(long userId, boolean enabled) { account(userId).setAutoSync(enabled); }
    @Transactional
    public void disconnect(long userId) {
        var account=account(userId);
        if (clientId.isBlank() || clientSecret.isBlank()) throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Configure the GitHub OAuth App first.");
        try { github.revokeGrant(clientId,clientSecret,token(account)); }
        catch (org.springframework.web.client.HttpClientErrorException.NotFound e) { /* Already revoked. */ }
        catch (org.springframework.web.client.RestClientException e) { throw new ResponseStatusException(BAD_GATEWAY,"Could not revoke GitHub access. Please try again."); }
        // Keep repository selection for the same account while removing its credential.
        account.setEncryptedAccessToken("");
    }
    GithubAccount account(long userId) {
        return accounts.findByUserId(userId).filter(a -> !a.getEncryptedAccessToken().isBlank()).orElseThrow(()->new ResponseStatusException(BAD_REQUEST,"Connect GitHub first."));
    }
    String token(GithubAccount account) { return encryption().decrypt(account.getEncryptedAccessToken()); }
    private EncryptionUtil encryption() {
        try { return new EncryptionUtil(key); }
        catch (IllegalArgumentException e) { throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Configure a valid GitHub encryption key."); }
    }
    public record RepoView(String owner, String name, String url, String branch, boolean selected) {}
    static RepoView view(GithubRepository repo) {
        return new RepoView(repo.getOwnerLogin(),repo.getRepositoryName(),repo.getRepositoryUrl(),repo.getDefaultBranch(),repo.isSelected());
    }
    @Transactional(readOnly=true)
    public List<RepoView> list(long userId) {
        var account=account(userId); String token=token(account); List<RepoView> all=new ArrayList<>();
        for (int page=1;page<=10;page++) {
            JsonNode list=github.get(token,"/user/repos?per_page=100&page="+page+"&affiliation=owner,collaborator,organization_member");
            if (list==null || !list.isArray()) throw new ResponseStatusException(BAD_GATEWAY,"Could not list GitHub repositories.");
            for (JsonNode repo : list) {
                if (!repo.path("permissions").path("push").asBoolean()) continue;
                all.add(new RepoView(repo.path("owner").path("login").asText(),repo.path("name").asText(),
                    repo.path("html_url").asText(),repo.path("default_branch").asText(),false));
            }
            if (list.size()<100) break;
        }
        return all;
    }
    @Transactional
    public RepoView select(long userId, String owner, String name, boolean create, boolean privateRepo) {
        var account=account(userId); String token=token(account); JsonNode remote;
        if (create) {
            if (name == null || !name.matches("[A-Za-z0-9_.-]{1,100}") || name.equals(".") || name.equals(".."))
                throw new ResponseStatusException(BAD_REQUEST,"Enter a valid repository name.");
            remote=github.post(token,"/user/repos",Map.of("name",name,"private",privateRepo,"auto_init",true,
                    "description","Solutions synced by CodeOrbit"));
        } else {
            if (owner == null || name == null || !owner.matches("[A-Za-z0-9-]{1,100}") || !name.matches("[A-Za-z0-9_.-]{1,100}"))
                throw new ResponseStatusException(BAD_REQUEST,"Invalid repository.");
            remote=github.get(token,"/repos/"+owner+"/"+name);
            if (!remote.path("permissions").path("push").asBoolean()) throw new ResponseStatusException(FORBIDDEN,"GitHub repository write access is required.");
        }
        String actualOwner=remote.path("owner").path("login").asText();
        String actualName=remote.path("name").asText();
        String branch=remote.path("default_branch").asText();
        String url=remote.path("html_url").asText();
        if (actualOwner.isBlank() || actualName.isBlank() || branch.isBlank() || url.isBlank())
            throw new ResponseStatusException(BAD_GATEWAY,"GitHub returned incomplete repository details.");
        if (github.contents(token,actualOwner,actualName,"README.md",branch)==null) {
            github.putContents(token,actualOwner,actualName,"README.md",branch,"Initialize CodeOrbit",
                    "# CodeOrbit\n\nSolutions synced by CodeOrbit.\n",null);
        }
        for (var old : repositories.findByGithubAccountId(account.getId())) old.setSelected(false);
        var repo=repositories.findByGithubAccountIdAndOwnerLoginAndRepositoryName(account.getId(),actualOwner,actualName).orElseGet(GithubRepository::new);
        repo.setGithubAccount(account);repo.setOwnerLogin(actualOwner);repo.setRepositoryName(actualName);
        repo.setRepositoryUrl(url);repo.setDefaultBranch(branch);repo.setSelected(true);repositories.save(repo);
        return view(repo);
    }
}
