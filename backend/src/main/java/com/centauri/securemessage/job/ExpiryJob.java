package com.centauri.securemessage.job;

import com.centauri.securemessage.repository.MessageRepository;
import com.centauri.securemessage.service.ExpiryPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ExpiryJob {
    private static final Logger log = LoggerFactory.getLogger(ExpiryJob.class);
    private final MessageRepository messages;
    private final ExpiryPolicy policy;

    public ExpiryJob(MessageRepository messages, ExpiryPolicy policy) {
        this.messages = messages;
        this.policy = policy;
    }

    @Scheduled(fixedDelayString = "${app.expiry.check-interval}")
    @Transactional
    public void expireOverdueMessages() {
        int expired = messages.expireSentBefore(policy.cutoff());
        if (expired > 0) {
            log.info("expired messages count={}", expired);
        }
    }
}
