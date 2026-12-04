package com.codeorbit.notification;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class PushService {
 private final EntityManager db;private final ObjectMapper json;private final PushGateway gateway;private final String publicKey,privateKey,subject;
 public PushService(EntityManager db,ObjectMapper json,PushGateway gateway,@Value("${app.vapid-public-key:}") String publicKey,@Value("${app.vapid-private-key:}") String privateKey,@Value("${app.vapid-subject:}") String subject){this.db=db;this.json=json;this.gateway=gateway;this.publicKey=publicKey;this.privateKey=privateKey;this.subject=subject;}
 public boolean configured(){return !publicKey.isBlank()&&!privateKey.isBlank()&&!subject.isBlank();}
 public String publicKey(){return publicKey;}
 public record Delivery(int attempted,int sent,int expired) {}
 @Transactional public Delivery sendToUser(long owner,String title,String body,String url){
   if(!configured())return new Delivery(0,0,0);
   int attempted=0,sent=0,expired=0;
   for(var s:db.createQuery("from PushSubscription p where p.user.id=:user",PushSubscription.class).setParameter("user",owner).getResultList()){
     attempted++;
     try{int status=gateway.send(publicKey,privateKey,subject,s,json.writeValueAsString(Map.of("title",title,"body",body,"url",url)));if(status==404||status==410){db.remove(s);expired++;}else if(status>=200&&status<300)sent++;else org.slf4j.LoggerFactory.getLogger(PushService.class).warn("Push service returned HTTP {}",status);
     }catch(Exception error){org.slf4j.LoggerFactory.getLogger(PushService.class).warn("Push delivery failed: {}",error.getClass().getSimpleName());}
   }
   return new Delivery(attempted,sent,expired);
 }
}
