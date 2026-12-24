package com.centauri.securemessage.job;

import com.centauri.securemessage.entity.MessageStatus;
import com.centauri.securemessage.repository.MessageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Proves the job really is scheduled. It has its own database so it cannot disturb other tests. */
@SpringBootTest(properties = {
        "app.expiry.job-enabled=true",
        "app.expiry.check-interval=PT0.1S",
        "spring.datasource.url=jdbc:h2:mem:scheduling;DB_CLOSE_DELAY=-1"})
@DirtiesContext
class ExpirySchedulingTest {
    @Autowired MessageRepository messages;

    @Test
    void overdueMessagesExpireWithoutAnyRequest() throws Exception {
        // EXT-1002 is SENT in the seed data, with a sent time well over 72 hours in the past. Put it back
        // to SENT after startup, so only a later scheduled run can expire it.
        var message = messages.findAllByExternalId("EXT-1002").get(0);
        message.setStatus(MessageStatus.SENT);
        messages.save(message);
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (status() != MessageStatus.EXPIRED && Instant.now().isBefore(deadline)) {
            Thread.sleep(50);
        }

        assertThat(status()).isEqualTo(MessageStatus.EXPIRED);
    }

    private MessageStatus status() {
        return messages.findAllByExternalId("EXT-1002").stream()
                .map(m -> m.getStatus()).findFirst().orElse(null);
    }
}
