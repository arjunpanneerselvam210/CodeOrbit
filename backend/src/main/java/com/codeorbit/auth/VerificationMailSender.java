package com.codeorbit.auth;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
@Component
public class VerificationMailSender {
 private final ResetDelivery delivery;
 public VerificationMailSender(ResetDelivery delivery){this.delivery=delivery;}
 @Async("resetEmailExecutor") public void send(String email,String link){delivery.sendVerification(email,link);}
}
