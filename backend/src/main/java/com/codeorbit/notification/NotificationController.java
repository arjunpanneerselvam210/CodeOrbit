package com.codeorbit.notification;
import com.codeorbit.user.User;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @Transactional
public class NotificationController {
 private final EntityManager db;private final com.codeorbit.activity.ActivityTimezoneService timezones;
 public NotificationController(EntityManager db,com.codeorbit.activity.ActivityTimezoneService timezones){this.db=db;this.timezones=timezones;}
 public record SettingsInput(boolean remindersEnabled,@NotNull LocalTime reminderTime,boolean streakAlertEnabled,@NotNull LocalTime streakAlertTime,boolean goalReminderEnabled,@NotNull String timezone) {}
 public record SettingsView(boolean remindersEnabled,LocalTime reminderTime,boolean streakAlertEnabled,LocalTime streakAlertTime,boolean goalReminderEnabled,String timezone) {}
 private ReminderSettings settings(Long user){var rows=db.createQuery("from ReminderSettings r where r.user.id=:user",ReminderSettings.class).setParameter("user",user).getResultList();if(!rows.isEmpty())return rows.get(0);var r=new ReminderSettings();r.setUser(db.find(User.class,user));db.persist(r);return r;}
 private SettingsView view(ReminderSettings r){return new SettingsView(r.isRemindersEnabled(),r.getReminderTime(),r.isStreakAlertEnabled(),r.getStreakAlertTime(),r.isGoalReminderEnabled(),r.getUser().getTimezone());}
 @GetMapping("/api/reminder-settings") public SettingsView get(@AuthenticationPrincipal Long user){return view(settings(user));}
 @PutMapping("/api/reminder-settings") public SettingsView set(@AuthenticationPrincipal Long user,@Valid @RequestBody SettingsInput in){try{ZoneId.of(in.timezone());}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid timezone.");}timezones.change(user,in.timezone());var r=settings(user);r.setRemindersEnabled(in.remindersEnabled());r.setReminderTime(in.reminderTime());r.setStreakAlertEnabled(in.streakAlertEnabled());r.setStreakAlertTime(in.streakAlertTime());r.setGoalReminderEnabled(in.goalReminderEnabled());return view(r);}
 public record Item(long id,Notification.Type type,String message,boolean read,Instant createdAt) {}
 @GetMapping("/api/notifications") public Map<String,Object> list(@AuthenticationPrincipal Long user){var items=db.createQuery("from Notification n where n.user.id=:user order by n.createdAt desc,n.id desc",Notification.class).setParameter("user",user).setMaxResults(10).getResultList().stream().map(n->new Item(n.getId(),n.getType(),n.getMessage(),n.isRead(),n.getCreatedAt())).toList();long unread=db.createQuery("select count(n) from Notification n where n.user.id=:user and n.read=false",Long.class).setParameter("user",user).getSingleResult();return Map.of("items",items,"unread",unread);}
 @PutMapping("/api/notifications/{id}/read") public void read(@AuthenticationPrincipal Long user,@PathVariable long id){var rows=db.createQuery("from Notification n where n.id=:id and n.user.id=:user",Notification.class).setParameter("id",id).setParameter("user",user).getResultList();if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Notification not found.");rows.get(0).setRead(true);}
 @DeleteMapping("/api/notifications/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@AuthenticationPrincipal Long user,@PathVariable long id){int deleted=db.createQuery("delete from Notification n where n.id=:id and n.user.id=:user").setParameter("id",id).setParameter("user",user).executeUpdate();if(deleted==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Notification not found.");}
 @PutMapping("/api/notifications/read-all") public void all(@AuthenticationPrincipal Long user){db.createQuery("update Notification n set n.read=true where n.user.id=:user").setParameter("user",user).executeUpdate();}
}
