package com.raviranjan.os.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * JPA infrastructure configuration.
 *
 * <p>Kept off the {@code @SpringBootApplication} class on purpose: annotations
 * on the application class are processed even in sliced tests
 * ({@code @WebMvcTest}), where JPA auto-configuration is excluded and there is
 * no {@code entityManagerFactory} bean — that made every controller slice test
 * fail to load its context. As a plain {@code @Configuration}, this class is
 * picked up by the full application but excluded from web slices.
 */
@Configuration
@EnableJpaRepositories(basePackages = "com.raviranjan.os.repository")
@EnableJpaAuditing
public class JpaConfig {
}
