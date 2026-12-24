package com.centauri.securemessage.config;

import com.centauri.securemessage.job.ExpiryJob;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turned off in tests, which run the job by hand against a clock they control. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.expiry.job-enabled", havingValue = "true", matchIfMissing = true)
class SchedulingConfig {

    /** The first scheduled run can beat the seed loader, so run once more when startup has finished. */
    @Bean
    ApplicationListener<ApplicationReadyEvent> expireAfterStartup(ExpiryJob job) {
        return event -> job.expireOverdueMessages();
    }
}
