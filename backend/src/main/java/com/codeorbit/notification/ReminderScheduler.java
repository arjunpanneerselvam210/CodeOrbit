package com.codeorbit.notification;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component
public class ReminderScheduler {
 private final EntityManager db;private final ReminderProcessor processor;
 public ReminderScheduler(EntityManager db,ReminderProcessor processor){this.db=db;this.processor=processor;}
 @Scheduled(cron="0 * * * * *") public void run(){int failed=0;var ids=db.createQuery("select r.id from ReminderSettings r where r.remindersEnabled=true or r.streakAlertEnabled=true or r.goalReminderEnabled=true",Long.class).getResultList();for(var id:ids)try{processor.process(id,Instant.now());}catch(Exception e){failed++;}if(failed>0)LoggerFactory.getLogger(ReminderScheduler.class).warn("Reminder processing failed for {} account(s)",failed);}
}
