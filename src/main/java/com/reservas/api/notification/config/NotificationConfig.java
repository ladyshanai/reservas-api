package com.reservas.api.notification.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Turns on background tasks ({@code @Async}) for notifications. They run on Spring Boot's
 * application task executor, sized in application.yaml (spring.task.execution).
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class NotificationConfig {
}
