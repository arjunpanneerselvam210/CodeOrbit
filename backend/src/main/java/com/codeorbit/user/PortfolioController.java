package com.codeorbit.user;

import com.codeorbit.analytics.AnalyticsController;
import com.codeorbit.platform.PlatformAccount;
import com.codeorbit.github.GithubSyncRecord;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import java.time.*;
import java.util.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.RestClientException;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/users")
@Transactional
public class PortfolioController {
    private final EntityManager db;
    private final AnalyticsController analytics;
    private final AvatarService avatars;
    private final RestTemplate http;
    public PortfolioController(EntityManager db, AnalyticsController analytics, AvatarService avatars, RestTemplate http) {
        this.db=db; this.analytics=analytics; this.avatars=avatars; this.http=http;
    }
    public record Visibility(boolean isPublic, boolean showStats, boolean showHeatmap, boolean showSolutions) {}
    private UserProfile profile(String username) {
        return db.createQuery("select p from UserProfile p join fetch p.user u where lower(u.username)=lower(:username) and p.isPublic=true",UserProfile.class)
            .setParameter("username",username).getResultList().stream().findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Profile not found or private."));
    }
    private Visibility visibility(UserProfile p) { return new Visibility(p.isPublic(),p.isShowStats(),p.isShowHeatmap(),p.isShowSolutions()); }
    public Visibility getVisibility(@AuthenticationPrincipal Long owner) {
        return visibility(db.createQuery("from UserProfile p where p.user.id=:id",UserProfile.class).setParameter("id",owner).getSingleResult());
    }
    public Visibility setVisibility(@AuthenticationPrincipal Long owner,@Valid @RequestBody Visibility input) {
        UserProfile p=db.createQuery("from UserProfile p where p.user.id=:id",UserProfile.class).setParameter("id",owner).getSingleResult();
        p.setPublic(input.isPublic());p.setShowStats(input.showStats());p.setShowHeatmap(input.showHeatmap());p.setShowSolutions(input.showSolutions());return visibility(p);
    }
    @Transactional(readOnly=true) public Map<String,Object> publicProfile(@PathVariable String username) { return build(profile(username)); }
    @Transactional(readOnly=true) public Map<String,Object> preview(@AuthenticationPrincipal Long owner) {
        return build(db.createQuery("select p from UserProfile p join fetch p.user where p.user.id=:id",UserProfile.class).setParameter("id",owner).getSingleResult());
    }
    private Map<String,Object> build(UserProfile p) {
        User u=p.getUser();long id=u.getId();Map<String,Object> result=new LinkedHashMap<>();
        result.put("fullName",u.getFullName());result.put("username",u.getUsername());
        result.put("bio",p.getBio());result.put("githubUrl",p.getGithubUrl());result.put("linkedinUrl",p.getLinkedinUrl());
        result.put("avatarUrl",p.getAvatarUrl()==null?null:"/api/users/"+u.getUsername()+"/public/avatar");
        result.put("visibility",visibility(p));
        var platforms=db.createQuery("from PlatformAccount a where a.user.id=:id order by a.platform",PlatformAccount.class).setParameter("id",id).getResultList();
        result.put("platforms",platforms.stream().map(a->Map.of("platform",a.getPlatform(),"username",a.getPlatformUsername(),"profileUrl",a.getProfileUrl())).toList());
        if(p.isShowStats()) {
            var dashboard=analytics.dashboard(id,"ALL",0);
            result.put("stats",Map.of("totalSolved",dashboard.get("totalProblems"),"currentStreak",dashboard.get("currentStreak"),"longestStreak",dashboard.get("longestStreak"),"difficulty",dashboard.get("difficulty")));
            result.put("topics",analytics.topics(id,"ALL",0).get("topics"));
            result.put("languages",analytics.languages(id,"ALL",0).get("languages"));
        }
        if(p.isShowHeatmap()) result.put("heatmap",analytics.heatmap(id,"ALL",LocalDate.now(ZoneId.of(u.getTimezone())).getYear()));
        if(p.isShowSolutions()) result.put("solutions",publicSolutions(id));
        return result;
    }
    public List<Map<String,String>> publicSolutions(long user) { return publicSolutions(user, 30); }
    private List<Map<String,String>> publicSolutions(long user, int limit) {
        var rows=db.createQuery("select g from GithubSyncRecord g join fetch g.repository r join fetch g.submission s join fetch s.problem where s.user.id=:user and g.syncStatus=:status order by g.syncedAt desc",GithubSyncRecord.class)
            .setParameter("user",user).setParameter("status",GithubSyncRecord.Status.SYNCED).setMaxResults(200).getResultList();
        Map<String,Boolean> checked=new HashMap<>();List<Map<String,String>> result=new ArrayList<>();
        for(var row:rows) {
            var repo=row.getRepository();String owner=repo.getOwnerLogin(),name=repo.getRepositoryName();
            if(!owner.matches("[A-Za-z0-9-]+") || !name.matches("[A-Za-z0-9_.-]+")) continue;
            String url="https://github.com/"+owner+"/"+name;
            if(!checked.containsKey(url) && checked.size()>=5) continue;
            boolean isPublic=checked.computeIfAbsent(url,ignored->isPublicRepository(owner,name,url));
            String commit=row.getCommitUrl();
            if(isPublic && commit!=null && commit.matches(java.util.regex.Pattern.quote(url)+"/commit/[a-fA-F0-9]{7,64}"))
                result.add(Map.of("title",row.getSubmission().getProblem().getTitle(),"platform",row.getSubmission().getPlatform().name(),"repositoryUrl",url,"commitUrl",commit,"syncedAt",row.getSyncedAt()==null?"":row.getSyncedAt().toString(),"language",Objects.toString(row.getSubmission().getLanguage(), "Unknown")));
        }
        return result.stream().limit(limit).toList();
    }
    public List<Map<String,String>> publicSubmissionHistory(long user) {
        return publicSolutions(user, 20);
    }
    private boolean isPublicRepository(String owner,String name,String expectedUrl) {
        try {
            JsonNode data=http.getForObject("https://api.github.com/repos/{owner}/{name}",JsonNode.class,owner,name);
            return data!=null && data.path("private").isBoolean() && !data.path("private").asBoolean()
                    && expectedUrl.equalsIgnoreCase(data.path("html_url").asText());
        } catch(RestClientException e) { return false; }
    }
    @Transactional(readOnly=true) public ResponseEntity<org.springframework.core.io.Resource> avatar(@PathVariable String username) {
        var avatar=avatars.current(profile(username).getUser().getId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(avatar.type()).body(avatar.resource());
    }
}
