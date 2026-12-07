package com.codeorbit.analytics;

import com.codeorbit.activity.DailyActivity;
import com.codeorbit.github.GithubSyncRecord;
import com.codeorbit.platform.Platform;
import com.codeorbit.platform.PlatformAccount;
import com.codeorbit.problem.*;
import com.codeorbit.streak.StreakService;
import com.codeorbit.submission.*;
import com.codeorbit.user.User;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@Transactional(readOnly = true)
public class AnalyticsController {
    private final EntityManager db;
    private final StreakService streaks;
    public AnalyticsController(EntityManager db, StreakService streaks) { this.db=db; this.streaks=streaks; }
    private Platform platform(String value) {
        if (value==null || value.equalsIgnoreCase("ALL")) return null;
        try { return Platform.valueOf(value.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Invalid platform"); }
    }
    private List<UserProblem> solved(long user, Platform filter) {
        return db.createQuery("select distinct up from UserProblem up join fetch up.problem p left join fetch p.topics where up.user.id=:user",UserProblem.class)
                .setParameter("user",user).getResultList().stream().filter(p->filter==null || p.getProblem().getPlatform()==filter).toList();
    }
    private List<Submission> accepted(long user, Platform filter) {
        return db.createQuery("from Submission s where s.user.id=:user and s.status=:status",Submission.class)
                .setParameter("user",user).setParameter("status",Verdict.ACCEPTED).getResultList().stream()
                .filter(s->filter==null || s.getPlatform()==filter).toList();
    }
    private List<DailyActivity> activity(long user, Platform filter) {
        return db.createQuery("from DailyActivity d where d.user.id=:user and d.acceptedCount>0",DailyActivity.class)
                .setParameter("user",user).getResultList().stream().filter(d->filter==null||d.getPlatform()==filter).toList();
    }
    private Instant rangeStart(long user, int months) {
        if (months != 0 && months != 6 && months != 12) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Invalid range");
        return months == 0 ? Instant.MIN : LocalDate.now(ZoneId.of(db.find(User.class,user).getTimezone()))
                .minusMonths(months).atStartOfDay(ZoneId.of(db.find(User.class,user).getTimezone())).toInstant();
    }
    private Map<String,Long> difficulties(List<UserProblem> rows) {
        Map<String,Long> result=new LinkedHashMap<>();
        for (String key:List.of("EASY","MEDIUM","HARD","UNKNOWN")) result.put(key,0L);
        rows.forEach(p->result.merge(p.getProblem().getDifficulty()==null?"UNKNOWN":p.getProblem().getDifficulty().name(),1L,Long::sum));
        return result;
    }
    @GetMapping("/api/activity/heatmap")
    public List<Map<String,Object>> heatmap(@AuthenticationPrincipal Long user,@RequestParam(defaultValue="ALL") String platform,@RequestParam int year) {
        if(year<1970 || year>9999) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Invalid year");
        var days=new TreeMap<LocalDate,Map<String,Integer>>();
        for(var row:activity(user,platform(platform))) if(row.getActivityDate().getYear()==year)
            days.computeIfAbsent(row.getActivityDate(),x->new LinkedHashMap<>()).merge(row.getPlatform().name(),row.getAcceptedCount(),Integer::sum);
        return days.entrySet().stream().map(e->Map.<String,Object>of("date",e.getKey(),"total",e.getValue().values().stream().mapToInt(Integer::intValue).sum(),"perPlatform",e.getValue())).toList();
    }
    @GetMapping("/api/analytics/difficulty")
    public Map<String,Object> difficulty(@AuthenticationPrincipal Long user,@RequestParam(defaultValue="ALL") String platform,@RequestParam(defaultValue="0") int months) {
        Instant since=rangeStart(user,months);
        return Map.of("basis","unique problems","counts",difficulties(solved(user,platform(platform)).stream().filter(p->!p.getFirstAcceptedAt().isBefore(since)).toList()));
    }
    @GetMapping("/api/analytics/languages")
    public Map<String,Object> languages(@AuthenticationPrincipal Long user,@RequestParam(defaultValue="ALL") String platform,@RequestParam(defaultValue="0") int months) {
        Instant since=rangeStart(user,months);
        var rows=accepted(user,platform(platform)).stream().filter(p->!p.getSubmittedAt().isBefore(since)).toList();
        var counts=rows.stream().collect(Collectors.groupingBy(Submission::getLanguage,TreeMap::new,Collectors.counting()));
        var values=counts.entrySet().stream().map(e->Map.of("language",(Object)e.getKey(),"count",e.getValue(),"percentage",rows.isEmpty()?0:Math.round(1000.0*e.getValue()/rows.size())/10.0)).toList();
        return Map.of("basis","accepted submissions","languages",values);
    }
    @GetMapping("/api/analytics/topics")
    public Map<String,Object> topics(@AuthenticationPrincipal Long user,@RequestParam(defaultValue="ALL") String platform,@RequestParam(defaultValue="0") int months) {
        Instant since=rangeStart(user,months);
        var solved=solved(user,platform(platform)).stream().filter(p->!p.getFirstAcceptedAt().isBefore(since)).toList();
        var counts=new HashMap<String,Long>();
        for(var p:solved) for(var t:p.getProblem().getTopics()) counts.merge(t.getName(),1L,Long::sum);
        var result=db.createQuery("from Topic t order by t.name",Topic.class).getResultList().stream().map(t->{
            long n=counts.getOrDefault(t.getName(),0L);String status=TopicThresholds.status(n);
            return Map.of("topic",(Object)t.getName(),"count",n,"status",status);
        }).toList();
        return Map.of("basis","unique problems","topics",result);
    }
    @GetMapping("/api/analytics/monthly")
    public List<Map<String,Object>> monthly(@AuthenticationPrincipal Long user,@RequestParam(defaultValue="ALL") String platform,@RequestParam int year) {
        ZoneId zone=ZoneId.of(db.find(User.class,user).getTimezone());
        long[] values=new long[12];
        for(var p:solved(user,platform(platform))) {var d=p.getFirstAcceptedAt().atZone(zone);if(d.getYear()==year) values[d.getMonthValue()-1]++;}
        List<Map<String,Object>> result=new ArrayList<>();for(int i=0;i<12;i++) result.add(Map.of("month",i+1,"solved",values[i]));return result;
    }
    @GetMapping("/api/analytics/dashboard")
    public Map<String,Object> dashboard(@AuthenticationPrincipal Long user,@RequestParam(defaultValue="ALL") String platform,@RequestParam(defaultValue="0") int months) {
        Platform filter=platform(platform);Instant since=rangeStart(user,months);var solved=solved(user,filter).stream().filter(p->!p.getFirstAcceptedAt().isBefore(since)).toList();var accepted=accepted(user,filter).stream().filter(p->!p.getSubmittedAt().isBefore(since)).toList();
        var days=activity(user,filter);var owner=db.find(User.class,user);var today=LocalDate.now(ZoneId.of(owner.getTimezone()));
        var streak=StreakService.calculate(days.stream().map(DailyActivity::getActivityDate).toList(),today);
        long github=db.createQuery("select count(g) from GithubSyncRecord g where g.submission.user.id=:user and g.syncStatus=:status",Long.class)
                .setParameter("user",user).setParameter("status",GithubSyncRecord.Status.SYNCED).getSingleResult();
        if(filter!=null) github=db.createQuery("select count(g) from GithubSyncRecord g where g.submission.user.id=:user and g.syncStatus=:status and g.submission.platform=:platform",Long.class)
                .setParameter("user",user).setParameter("status",GithubSyncRecord.Status.SYNCED).setParameter("platform",filter).getSingleResult();
        var accounts=db.createQuery("from PlatformAccount p where p.user.id=:user",PlatformAccount.class).setParameter("user",user).getResultList();
        var platformRows=accounts.stream().filter(a->filter==null||a.getPlatform()==filter).map(a->{
            Map<String,Object> row=new LinkedHashMap<>();row.put("platform",a.getPlatform());row.put("importedTotal",a.getImportedTotal());
            row.put("importedEasy",a.getImportedEasy());row.put("importedMedium",a.getImportedMedium());row.put("importedHard",a.getImportedHard());row.put("profileSolvedTotal",a.getProfileSolvedTotal());row.put("profileSolvedAt",a.getProfileSolvedAt());
            row.put("trackedTotal",solved.stream().filter(p->p.getProblem().getPlatform()==a.getPlatform()).count());row.put("lastSyncedAt",a.getLastSyncedAt());return row;
        }).toList();
        var series=new TreeMap<LocalDate,Long>();for(var p:solved){var date=p.getFirstAcceptedAt().atZone(ZoneId.of(owner.getTimezone())).toLocalDate();if(YearMonth.from(date).equals(YearMonth.from(today)))series.merge(date,1L,Long::sum);}
        Map<String,Object> out=new LinkedHashMap<>();out.put("totalProblems",solved.size());out.put("acceptedSubmissions",accepted.size());out.put("githubSolutions",github);
        out.put("currentStreak",streak.currentStreak());out.put("longestStreak",streak.longestStreak());out.put("activeDays",streak.activeDays());out.put("connectedPlatforms",accounts.size());
        out.put("difficulty",difficulties(solved));out.put("platforms",platformRows);out.put("solvedThisMonth",series);return out;
    }
}
