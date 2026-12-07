package com.codeorbit.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import java.util.List;
import java.util.Map;

/** Delivers reset links without revealing whether an account exists to the caller. */
@Component
public class ResetDelivery {
    private static final Logger log = LoggerFactory.getLogger(ResetDelivery.class);
    private final String mode;
    private final String from;
    private final JavaMailSender sender;
    private final String apiKey;
    private final RestTemplate http;

    public ResetDelivery(@Value("${app.reset-delivery:log}") String mode,
                         @Value("${app.reset-mail-from:}") String from,
                         @Value("${spring.mail.host:}") String host,
                         ObjectProvider<JavaMailSender> sender,
                         @Value("${app.brevo-api-key:}") String apiKey, RestTemplate http) {
        this.mode = mode;
        this.from = from;
        this.apiKey = apiKey;
        this.http = http;
        if (!mode.equals("log") && !mode.equals("smtp") && !mode.equals("brevo")) throw new IllegalStateException("RESET_DELIVERY must be log, smtp or brevo");
        if (mode.equals("smtp") && (host.isBlank() || from.isBlank()))
            throw new IllegalStateException("SMTP_HOST and RESET_MAIL_FROM must be configured for SMTP reset delivery");
        if (mode.equals("brevo") && (apiKey.isBlank() || from.isBlank()))
            throw new IllegalStateException("BREVO_API_KEY and RESET_MAIL_FROM must be configured for Brevo reset delivery");
        this.sender = mode.equals("smtp") ? sender.getIfAvailable() : null;
        if (mode.equals("smtp") && this.sender == null) throw new IllegalStateException("SMTP mail sender is unavailable");
    }

    public void send(String recipient, String link) {
        sendMessage(recipient, link, "Reset your CodeOrbit password",
                "Use this link to reset your CodeOrbit password. It expires in 30 minutes.", "password reset");
    }

    public void sendVerification(String recipient, String link) {
        sendMessage(recipient, link, "Verify your CodeOrbit email",
                "Use this link to verify your CodeOrbit email address. It expires in 24 hours.", "email verification");
    }

    private void sendMessage(String recipient, String link, String subject, String introduction, String purpose) {
        if (mode.equals("log")) {
            log.info("Development {} link: {}", purpose, link);
            return;
        }
        String text = introduction + "\n\n" + link
                + "\n\nIf you did not request this, you can ignore this message.";
        if (mode.equals("brevo")) {
            HttpHeaders headers = new HttpHeaders();
            headers.set("api-key", apiKey);
            headers.setContentType(MediaType.APPLICATION_JSON);
            var body = Map.of("sender", Map.of("email", from, "name", "CodeOrbit"),
                    "to", List.of(Map.of("email", recipient)), "subject", subject, "textContent", text);
            try { http.postForEntity("https://api.brevo.com/v3/smtp/email", new HttpEntity<>(body, headers), Void.class); }
            catch (RestClientException e) { log.warn("Password reset email delivery failed; check Brevo configuration and provider availability."); }
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(text);
        try { sender.send(message); }
        catch (org.springframework.mail.MailException e) {
            // Do not leak the address, reset token or SMTP credentials in logs or the response.
            log.warn("Password reset email delivery failed; check SMTP configuration and provider availability.");
        }
    }
}
