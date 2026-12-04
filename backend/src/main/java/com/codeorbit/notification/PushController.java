package com.codeorbit.notification;
import com.codeorbit.user.User;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/push") @Transactional
public class PushController {
 private final EntityManager db;private final PushService push;
 public PushController(EntityManager db,PushService push){this.db=db;this.push=push;}
 public record Keys(@NotBlank @Size(max=1024) String p256dh,@NotBlank @Size(max=1024) String auth){}
 @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown=true)
 public record Input(@NotBlank @Size(max=2048) String endpoint,@NotNull @Valid Keys keys){}
 @GetMapping("/config") public Map<String,Object> config(){return Map.of("configured",push.configured(),"publicKey",push.publicKey());}
 @PostMapping("/subscribe") public void subscribe(@AuthenticationPrincipal Long user,@Valid @RequestBody Input in){
   URI uri;try{uri=URI.create(in.endpoint());}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid push endpoint.");}
   if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||!(uri.getHost().equals("fcm.googleapis.com")||uri.getHost().endsWith(".push.services.mozilla.com")||uri.getHost().endsWith(".push.apple.com")))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported push endpoint.");
   var rows=db.createQuery("from PushSubscription p where p.endpoint=:endpoint",PushSubscription.class).setParameter("endpoint",in.endpoint()).getResultList();
   PushSubscription s=rows.isEmpty()?new PushSubscription():rows.get(0);if(!rows.isEmpty()&&!s.getUser().getId().equals(user))throw new ResponseStatusException(HttpStatus.CONFLICT,"Subscription belongs to another account.");
   s.setUser(db.find(User.class,user));s.setEndpoint(in.endpoint());s.setP256dh(in.keys().p256dh());s.setAuth(in.keys().auth());if(rows.isEmpty())db.persist(s);
 }
 public record Endpoint(@NotBlank String endpoint){}
 @PostMapping("/status") public Map<String,Boolean> status(@AuthenticationPrincipal Long user,@Valid @RequestBody Endpoint in){
   long count=db.createQuery("select count(p) from PushSubscription p where p.user.id=:user and p.endpoint=:endpoint",Long.class)
       .setParameter("user",user).setParameter("endpoint",in.endpoint()).getSingleResult();
   return Map.of("enabled",count>0);
 }
 @DeleteMapping("/subscribe") public void delete(@AuthenticationPrincipal Long user,@Valid @RequestBody Endpoint in){db.createQuery("delete from PushSubscription p where p.user.id=:user and p.endpoint=:endpoint").setParameter("user",user).setParameter("endpoint",in.endpoint()).executeUpdate();}
 @PostMapping("/test") public org.springframework.http.ResponseEntity<?> test(@AuthenticationPrincipal Long user){
   if(!push.configured())return org.springframework.http.ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message","Push keys are not configured."));
   var result=push.sendToUser(user,"CodeOrbit test","Push notifications are working.","/dashboard");
   if(result.attempted()==0)return org.springframework.http.ResponseEntity.badRequest().body(Map.of("message","Enable push on this browser first."));
   if(result.sent()==0)return org.springframework.http.ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("message","Push service did not accept the notification. Check the subscription and try again."));
   return org.springframework.http.ResponseEntity.ok(Map.of("sent",result.sent()));
 }
}
