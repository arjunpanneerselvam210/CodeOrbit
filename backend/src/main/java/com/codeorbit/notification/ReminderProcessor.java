package com.codeorbit.notification;
import com.codeorbit.goals.UserGoal;
import com.codeorbit.streak.StreakService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.*;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class ReminderProcessor {
 private final EntityManager db;private final PushService push;
 public ReminderProcessor(EntityManager db,PushService push){this.db=db;this.push=push;}
 public static boolean shouldSend(ZonedDateTime now,LocalTime time,LocalDate lastSent,boolean hasActivity){return !hasActivity&&!now.toLocalTime().isBefore(time)&&!now.toLocalDate().equals(lastSent);}
 private void send(ReminderSettings r,Notification.Type type,String text){var n=new Notification();n.setUser(r.getUser());n.setType(type);n.setMessage(text);db.persist(n);push.sendToUser(r.getUser().getId(),"CodeOrbit",text,"/dashboard");}
 @Transactional public void process(long id,Instant now){
   ReminderSettings r=db.find(ReminderSettings.class,id,LockModeType.PESSIMISTIC_WRITE);if(r==null)return;
   var local=now.atZone(ZoneId.of(r.getUser().getTimezone()));var today=local.toLocalDate();long user=r.getUser().getId();
   var dates=db.createQuery("select distinct d.activityDate from DailyActivity d where d.user.id=:user and d.acceptedCount>0",LocalDate.class).setParameter("user",user).getResultList();
   boolean active=dates.contains(today);
   if(r.isRemindersEnabled()&&shouldSend(local,r.getReminderTime(),r.getLastReminderDate(),active)){r.setLastReminderDate(today);send(r,Notification.Type.DAILY_REMINDER,"You haven't solved a problem today. Keep your streak alive!");}
   int streak=StreakService.calculate(dates,today).currentStreak();
   if(r.isStreakAlertEnabled()&&streak>0&&shouldSend(local,r.getStreakAlertTime(),r.getLastStreakAlertDate(),active)){r.setLastStreakAlertDate(today);send(r,Notification.Type.STREAK_AT_RISK,"Your "+streak+"-day streak ends tonight!");}
   long goals=db.createQuery("select count(g) from UserGoal g where g.user.id=:user and g.goalType=:type and g.status=:status and g.startDate<=:day and (g.endDate is null or g.endDate>=:day)",Long.class).setParameter("user",user).setParameter("type",UserGoal.Type.DAILY).setParameter("status",UserGoal.Status.ACTIVE).setParameter("day",today).getSingleResult();
   if(r.isGoalReminderEnabled()&&goals>0&&shouldSend(local,r.getReminderTime(),r.getLastGoalReminderDate(),active)){r.setLastGoalReminderDate(today);send(r,Notification.Type.GOAL_REMINDER,"You haven't started today's coding goal yet.");}
 }
}
