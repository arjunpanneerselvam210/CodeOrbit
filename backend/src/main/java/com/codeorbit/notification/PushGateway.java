package com.codeorbit.notification;
import java.security.Security;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Component;
@Component
public class PushGateway {
 public int send(String publicKey,String privateKey,String subject,PushSubscription subscription,String payload) throws Exception {
  if(Security.getProvider("BC")==null)Security.addProvider(new BouncyCastleProvider());
  var service=new nl.martijndwars.webpush.PushService(publicKey,privateKey,subject);
  var message=new nl.martijndwars.webpush.Notification(subscription.getEndpoint(),subscription.getP256dh(),subscription.getAuth(),payload);
  var response=service.send(message,nl.martijndwars.webpush.Encoding.AES128GCM);
  int status=response.getStatusLine().getStatusCode();
  if(status>=400 && response.getEntity()!=null){
   String detail=org.apache.http.util.EntityUtils.toString(response.getEntity());
   String lower=detail.toLowerCase(java.util.Locale.ROOT);
   String category=java.util.List.of("vapid","registration","sender","invalid","authentication","authorization","permission","jwt","token","denied","blocked","proxy","quota","access","audience","expiration","expired","future","signature","project","credentials","mismatch","unauthorized","restricted","api","key","origin").stream().filter(lower::contains).collect(java.util.stream.Collectors.joining(","));
   org.slf4j.LoggerFactory.getLogger(PushGateway.class).warn("Push rejection category: {}",category);
  }
  return status;
 }
}
