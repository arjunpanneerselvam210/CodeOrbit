package com.codeorbit.notification;
import com.codeorbit.user.User;
import jakarta.persistence.EntityManager;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
@Component
public class ReminderDefaults implements ApplicationRunner {
 private final EntityManager db;
 public ReminderDefaults(EntityManager db){this.db=db;}
 @Override @Transactional public void run(ApplicationArguments args){
   for(User user:db.createQuery("select u from User u where not exists (select r.id from ReminderSettings r where r.user=u)",User.class).getResultList()){
     var settings=new ReminderSettings();settings.setUser(user);db.persist(settings);
   }
 }
}
