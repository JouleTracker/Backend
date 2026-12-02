package com.jouletracker.platform.iam.infrastructure.email.brevo;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Provides a non-blocking virtual-thread {@link ExecutorService} dedicated to asynchronous
 * transactional email dispatch so HTTP endpoints and database transactions never block
 * on external Brevo API round-trips.
 */
@Configuration
public class EmailAsyncConfiguration {

    public static final String EMAIL_TASK_EXECUTOR = "emailTaskExecutor";

    @Bean(name = EMAIL_TASK_EXECUTOR, destroyMethod = "close")
    public ExecutorService emailTaskExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
