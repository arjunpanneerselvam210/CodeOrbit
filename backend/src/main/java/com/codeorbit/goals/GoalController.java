package com.codeorbit.goals;
import com.codeorbit.problem.Topic;
import com.codeorbit.user.User;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/goals") @Transactional
public class GoalController {
  private final EntityManager db;
  public GoalController(EntityManager db){this.db=db;}
  public record Input(@NotNull UserGoal.Type goalType, Long topicId, @Min(1) @Max(1000) int targetValue, LocalDate startDate, LocalDate endDate) {}
  public record View(long id,UserGoal.Type goalType,Long topicId,String topic,int targetValue,LocalDate startDate,LocalDate endDate,String status,long currentValue,int percent) {}
  private UserGoal owned(long owner,long id){return db.createQuery("from UserGoal g where g.id=:id and g.user.id=:owner",UserGoal.class).setParameter("id",id).setParameter("owner",owner).getResultList().stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Goal not found."));}
  private void apply(UserGoal goal,Input input,User user){
    goal.setGoalType(input.goalType());goal.setTargetValue(input.targetValue());
    LocalDate today=LocalDate.now(ZoneId.of(user.getTimezone()));
    goal.setStartDate(input.startDate()==null?(input.goalType()==UserGoal.Type.WEEKLY?today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)):today):input.startDate());goal.setEndDate(input.endDate());
    if(goal.getEndDate()!=null&&goal.getEndDate().isBefore(goal.getStartDate()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"End date must follow start date.");
    if(input.goalType()==UserGoal.Type.TOPIC){if(input.topicId()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose a topic.");Topic topic=db.find(Topic.class,input.topicId());if(topic==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Topic not found.");goal.setTopic(topic);}else goal.setTopic(null);
  }
  private View view(UserGoal g){
    ZoneId zone=ZoneId.of(g.getUser().getTimezone());LocalDate today=LocalDate.now(zone);
    LocalDate start=g.getStartDate(),end=g.getEndDate();
    LocalDate until=end!=null&&end.isBefore(today)?end:today;
    if(g.getGoalType()==UserGoal.Type.DAILY && until.isAfter(start))start=until;
    if(g.getGoalType()==UserGoal.Type.WEEKLY){LocalDate monday=until.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));if(monday.isAfter(start))start=monday;}
    Instant from=start.atStartOfDay(zone).toInstant(),to=until.plusDays(1).atStartOfDay(zone).toInstant();
    long n=0;
    if(!until.isBefore(start)){
      String jpql="select count(distinct s.problem.id) from Submission s where s.user.id=:user and s.status=:accepted and s.submittedAt>=:start and s.submittedAt<:end"+(g.getTopic()!=null?" and :topic member of s.problem.topics":"");
      var q=db.createQuery(jpql,Long.class).setParameter("user",g.getUser().getId()).setParameter("accepted",com.codeorbit.submission.Verdict.ACCEPTED).setParameter("start",from).setParameter("end",to);
      if(g.getTopic()!=null)q.setParameter("topic",g.getTopic());n=q.getSingleResult();
    }
    String status=end!=null&&today.isAfter(end)&&n<g.getTargetValue()?"EXPIRED":n>=g.getTargetValue()?"COMPLETED":"ACTIVE";
    return new View(g.getId(),g.getGoalType(),g.getTopic()==null?null:g.getTopic().getId(),g.getTopic()==null?null:g.getTopic().getName(),g.getTargetValue(),g.getStartDate(),end,status,n,(int)Math.min(100,100*n/g.getTargetValue()));
  }
  @GetMapping public List<View> list(@AuthenticationPrincipal Long owner){return db.createQuery("from UserGoal g where g.user.id=:owner order by g.id desc",UserGoal.class).setParameter("owner",owner).getResultList().stream().map(this::view).toList();}
  @PostMapping @ResponseStatus(HttpStatus.CREATED) public View create(@AuthenticationPrincipal Long owner,@Valid @RequestBody Input input){var user=db.find(User.class,owner);var g=new UserGoal();g.setUser(user);apply(g,input,user);db.persist(g);db.flush();return view(g);}
  @PutMapping("/{id}") public View update(@AuthenticationPrincipal Long owner,@PathVariable long id,@Valid @RequestBody Input input){var g=owned(owner,id);apply(g,input,g.getUser());return view(g);}
  @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@AuthenticationPrincipal Long owner,@PathVariable long id){db.remove(owned(owner,id));}
  @GetMapping("/topics") public List<Map<String,Object>> topics(){return db.createQuery("from Topic t order by t.name",Topic.class).getResultList().stream().map(t->Map.<String,Object>of("id",t.getId(),"name",t.getName())).toList();}
}
