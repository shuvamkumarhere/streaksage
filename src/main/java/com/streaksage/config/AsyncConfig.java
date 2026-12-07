package com.streaksage.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Enables @Async (emails). Uses Spring Boot's auto-configured "applicationTaskExecutor". */
@Configuration
@EnableAsync
public class AsyncConfig {
}
