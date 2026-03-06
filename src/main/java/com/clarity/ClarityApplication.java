package com.clarity;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Clarity – Couple Finance Manager
 *
 * <p>
 * Entry point for the modular monolith. Uses Spring's built-in
 * {@code @Scheduled} for nightly retention and recurring expense jobs
 * (no Quartz overhead needed for a single-instance monolith).
 * {@code @EnableAsync} activates the async thread pool used by the
 * retention UPSERT after Quick Add commits.
 * </p>
 */
@SpringBootApplication
@EnableScheduling
@EnableAsync
public class ClarityApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClarityApplication.class, args);
    }
}
