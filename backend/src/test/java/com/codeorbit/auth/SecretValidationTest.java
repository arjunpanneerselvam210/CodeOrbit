package com.codeorbit.auth;

import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.assertj.core.api.Assertions.*;

class SecretValidationTest {
    private MockEnvironment valid() {
        return new MockEnvironment().withProperty("app.jwt-secret", Base64.getEncoder().encodeToString("12345678901234567890123456789012".getBytes()))
                .withProperty("app.github-encryption-key", Base64.getEncoder().encodeToString(new byte[32]));
    }
    @Test void rejectsInvalidAndTestSecretsOutsideDev() {
        assertThatCode(() -> new SecretValidation(valid())).doesNotThrowAnyException();
        assertThatThrownBy(() -> new SecretValidation(valid().withProperty("app.jwt-secret", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SecretValidation(valid().withProperty("app.jwt-secret", "bad!"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SecretValidation(valid().withProperty("app.github-encryption-key", "YWJj"))).isInstanceOf(IllegalStateException.class);
    }
    @Test void devAllowsTestSecretsButProdNeverAllowsLogDelivery() {
        var dev = new MockEnvironment(); dev.setActiveProfiles("dev");
        assertThatCode(() -> new SecretValidation(dev)).doesNotThrowAnyException();
        var prod = valid(); prod.setActiveProfiles("prod");
        assertThatThrownBy(() -> new SecretValidation(prod)).hasMessageContaining("RESET_DELIVERY");
        prod.setProperty("app.reset-delivery", "brevo");
        assertThatCode(() -> new SecretValidation(prod)).doesNotThrowAnyException();
    }
}
