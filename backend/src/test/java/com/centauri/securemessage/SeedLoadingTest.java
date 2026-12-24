package com.centauri.securemessage;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class SeedLoadingTest {
    @Autowired UserRepository users;
    @Autowired MessageRepository messages;
    @Autowired SeedLoader loader;

    @Test
    void loadsSeedsSafelyAndIdempotently() throws Exception {
        loader.loadUsers();
        loader.loadMessages();

        assertThat(users.count()).isEqualTo(4);
        assertThat(users.findByAddress("frank@lakeside.direct.example")).isPresent();

        var password = users.findByAddress("bob@riverside.direct.example").orElseThrow();
        assertThat(password.getPasswordHash()).startsWith("$2");
        assertThat(password.getPasswordHash()).doesNotContain("Passw0rd");
        assertThat(new BCryptPasswordEncoder().matches("Passw0rd!1", password.getPasswordHash())).isTrue();

        assertThat(messages.findByExternalId("EXT-1001")).isPresent()
                .get().extracting(MessageEntity::getStatus).isEqualTo(MessageStatus.DELIVERED);
        assertThat(messages.count()).isEqualTo(11); // 13 records, one duplicate and one cancelled

        var unknownRecipient = messages.findByExternalId("EXT-1004").orElseThrow();
        assertThat(unknownRecipient.getWarningCodes()).contains("recipient not found");

        var uncertain = messages.findByExternalId("EXT-1007").orElseThrow();
        assertThat(uncertain.isTimeUncertain()).isTrue();
        assertThat(uncertain.getSentAtText()).isEqualTo("2026-11-15");
        assertThat(uncertain.getSentAt()).isNull();

        assertThat(messages.findByExternalId("EXT-1011").orElseThrow().getBody()).isNull();
        assertThat(messages.findByExternalId("EXT-1012").orElseThrow().getWarningCodes())
                .contains("delivery time before sent");
        assertThat(messages.findByExternalId("EXT-1013").orElseThrow().getWarningCodes())
                .contains("unverified sender");
        assertThat(messages.findByExternalId("EXT-1005").orElseThrow().getWarningCodes())
                .contains("sender deactivated");
        assertThat(messages.findByExternalId("EXT-1008").orElseThrow().getWarningCodes())
                .contains("subject SSN masked");

        long countBefore = messages.count();
        loader.loadUsers();
        loader.loadMessages();
        assertThat(users.count()).isEqualTo(4);
        assertThat(messages.count()).isEqualTo(countBefore);
    }
}
