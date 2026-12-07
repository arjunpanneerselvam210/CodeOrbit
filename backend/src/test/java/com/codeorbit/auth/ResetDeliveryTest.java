package com.codeorbit.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResetDeliveryTest {
    @SuppressWarnings("unchecked")
    @Test void smtpBuildsAnEmailVerificationMessage() {
        JavaMailSender sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        var delivery = new ResetDelivery("smtp", "noreply@example.com", "smtp.example.com", provider, "", new org.springframework.web.client.RestTemplate());
        delivery.sendVerification("user@example.com", "https://example.com/verify-email?token=test-token");
        var message=org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertThat(message.getValue().getSubject()).isEqualTo("Verify your CodeOrbit email");
        assertThat(message.getValue().getText()).contains("verify-email?token=test-token", "24 hours");
    }
    @SuppressWarnings("unchecked")
    @Test void smtpDeliversTheResetLinkAndRequiresConfiguration() {
        JavaMailSender sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        var http = new org.springframework.web.client.RestTemplate();
        var delivery = new ResetDelivery("smtp", "noreply@example.com", "smtp.example.com", provider, "", http);
        delivery.send("user@example.com", "https://example.com/reset-password?token=test-token");
        var message = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertThat(message.getValue().getTo()).containsExactly("user@example.com");
        assertThat(message.getValue().getFrom()).isEqualTo("noreply@example.com");
        assertThat(message.getValue().getText()).contains("https://example.com/reset-password?token=test-token");
        doThrow(new MailSendException("private provider details")).when(sender).send(any(SimpleMailMessage.class));
        assertThatCode(() -> delivery.send("user@example.com", "sensitive-token")).doesNotThrowAnyException();
        assertThatThrownBy(() -> new ResetDelivery("smtp", "", "smtp.example.com", provider, "", http))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new ResetDelivery("unknown", "", "", provider, "", http))
                .isInstanceOf(IllegalStateException.class);
    }
    @SuppressWarnings("unchecked")
    @Test void brevoUsesHttpsApiAndKeepsFailuresPrivate() {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        var http = new org.springframework.web.client.RestTemplate();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(http).build();
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.header("api-key", "test-key"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath("$.to[0].email").value("user@example.com"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath("$.textContent").value(org.hamcrest.Matchers.containsString("test-token")))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess());
        var delivery = new ResetDelivery("brevo", "noreply@example.com", "", provider, "test-key", http);
        delivery.send("user@example.com", "https://example.com/reset-password?token=test-token");
        server.verify();
        assertThatThrownBy(() -> new ResetDelivery("brevo", "noreply@example.com", "", provider, "", http))
                .isInstanceOf(IllegalStateException.class);
    }
}
