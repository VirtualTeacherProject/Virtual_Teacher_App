package com.MarianFinweFeanor.Virtual_Teacher.Config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * SCRUM-46: lets @Async listeners (the enrollment-confirmation email) run on
 * Spring Boot's task executor, so a slow mail server never slows a request.
 */
@Configuration
@EnableAsync
public class AsyncConfig {
}
