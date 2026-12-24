package com.centauri.securemessage.expiry;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turned off in tests, which run the job by hand against a clock they control. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.expiry.job-enabled", havingValue = "true", matchIfMissing = true)
class SchedulingConfig {
}
