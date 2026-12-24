package com.centauri.securemessage.job;

import com.centauri.securemessage.entity.MessageStatus;
import com.centauri.securemessage.repository.MessageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import static org.assertj.core.api.Assertions.assertThat;

/** With an hour between scheduled runs, seeded messages can only be expired by the run after startup. */
@SpringBootTest(properties = {
        "app.expiry.job-enabled=true",
        "app.expiry.check-interval=PT1H",
        "spring.datasource.url=jdbc:h2:mem:startup;DB_CLOSE_DELAY=-1"})
@DirtiesContext
class ExpiryAtStartupTest {
    @Autowired MessageRepository messages;

    @Test
    void overdueSeedMessagesAreExpiredAsSoonAsTheApplicationIsUp() {
        assertThat(messages.findAllByExternalId("EXT-1002"))
                .singleElement()
                .satisfies(m -> assertThat(m.getStatus()).isEqualTo(MessageStatus.EXPIRED));
    }
}
