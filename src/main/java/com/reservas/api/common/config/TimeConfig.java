package com.reservas.api.common.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Business clock (Argentina time zone) and scheduled jobs. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class TimeConfig {

    @Bean
    Clock businessClock(@Value("${app.time-zone}") String timeZone) {
        return Clock.system(ZoneId.of(timeZone));
    }
}
