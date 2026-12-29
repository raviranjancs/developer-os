package com.raviranjan.os.service.mail;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/** Regression: two constructors without @Autowired made Spring seek a default ctor and crash startup. */
class ResendMailTransportWiringTest {
    @Configuration
    @Import(ResendMailTransport.class)
    static class Config {
        @Bean ObjectMapper objectMapper() { return new ObjectMapper(); }
    }

    @Test
    void componentWiresWithConfiguredProperties() {
        new ApplicationContextRunner()
            .withUserConfiguration(Config.class)
            .withPropertyValues("app.mail.resend.api-key=test-key", "app.mail.resend.from=from@example.com")
            .run(ctx -> {
                assertThat(ctx).hasNotFailed();
                assertThat(ctx.getBean(MailTransport.class).isConfigured()).isTrue();
            });
    }

    @Test
    void componentWiresUnconfiguredHonestly() {
        new ApplicationContextRunner()
            .withUserConfiguration(Config.class)
            .run(ctx -> {
                assertThat(ctx).hasNotFailed();
                assertThat(ctx.getBean(MailTransport.class).isConfigured()).isFalse();
            });
    }

    @Test
    void springConstructorIsAutowired() throws Exception {
        var ctor = ResendMailTransport.class.getConstructor(String.class, String.class, ObjectMapper.class);
        assertThat(ctor.isAnnotationPresent(Autowired.class)).isTrue();
    }
}
