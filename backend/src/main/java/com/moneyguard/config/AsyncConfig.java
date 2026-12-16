package com.moneyguard.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Webhooks must answer within 2 seconds, so message processing runs asynchronously
 * (on virtual threads, see spring.threads.virtual.enabled). Scheduling drives retries
 * and, later, weekly summaries.
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {
}
