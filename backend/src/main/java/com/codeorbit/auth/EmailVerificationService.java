package com.codeorbit.auth;

import com.codeorbit.user.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.security.SecureRandom;
import java.time.*;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class EmailVerificationService {
 private final UserRepository users; private final EntityManager db; private final VerificationMailSender sender; private final String frontend;
 public EmailVerificationService(UserRepository users,EntityManager db,VerificationMailSender sender,@Value("${app.frontend-url}") String frontend){this.users=users;this.db=db;this.sender=sender;this.frontend=frontend;}
 @Transactional public void issue(long userId) {
  var user=users.lockById(userId).orElseThrow(); if(user.isEmailVerified())return;
  byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);String raw=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  var token=new EmailVerificationToken();token.setUser(user);token.setEmail(user.getEmail());token.setTokenHash(JwtUtil.hash(raw));token.setExpiresAt(Instant.now().plus(Duration.ofHours(24)));db.persist(token);
  String email=user.getEmail(),link=frontend+"/verify-email?token="+raw;
  TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){try{sender.send(email,link);}catch(org.springframework.core.task.TaskRejectedException e){org.slf4j.LoggerFactory.getLogger(EmailVerificationService.class).warn("Verification email queue is full; request was not processed.");}}});
 }
 @Transactional public void verify(String raw) {
  if(raw==null||!raw.matches("[A-Za-z0-9_-]{43}"))throw invalid();
  String hash=JwtUtil.hash(raw);
  var owner=db.createQuery("select t.user.id from EmailVerificationToken t where t.tokenHash=:hash",Long.class).setParameter("hash",hash).getResultStream().findFirst().orElseThrow(EmailVerificationService::invalid);
  var user=users.lockById(owner).orElseThrow(EmailVerificationService::invalid);
  var token=db.createQuery("from EmailVerificationToken t where t.tokenHash=:hash",EmailVerificationToken.class).setParameter("hash",hash).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultStream().findFirst().orElseThrow(EmailVerificationService::invalid);
  if(token.isUsed()||!token.getExpiresAt().isAfter(Instant.now())||!token.getEmail().equals(user.getEmail()))throw invalid();
  user.setEmailVerified(true);
  db.createQuery("update EmailVerificationToken t set t.used=true where t.user.id=:id and t.used=false").setParameter("id",owner).executeUpdate();
 }
 private static ResponseStatusException invalid(){return new ResponseStatusException(BAD_REQUEST,"Verification link is invalid or expired");}
}
