package com.centauri.securemessage.job;

import com.centauri.securemessage.MutableClock;
import com.centauri.securemessage.entity.MessageEntity;
import com.centauri.securemessage.entity.MessageStatus;
import com.centauri.securemessage.repository.MessageRepository;
import com.centauri.securemessage.repository.UserRepository;
import com.centauri.securemessage.seed.SeedLoader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@Import(ExpiryTest.TestBeans.class)
class ExpiryTest {
    private static final Instant SENT_AT = Instant.parse("2026-12-24T12:00:00Z");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired MessageRepository messages;
    @Autowired SeedLoader loader;
    @Autowired MutableClock clock;
    @Autowired ExpiryJob job;

    @BeforeEach
    void emptyMailbox() throws Exception {
        messages.deleteAll();
        users.deleteAll();
        loader.run();
        messages.deleteAll();
        clock.now = SENT_AT;
    }

    @Test
    void theJobExpiresOnlyMessagesSentMoreThan72HoursAgo() {
        long id = save(MessageStatus.SENT, SENT_AT);

        clock.now = SENT_AT.plus(Duration.ofHours(72)).minusSeconds(1);
        job.expireOverdueMessages();
        assertThat(statusOf(id)).isEqualTo(MessageStatus.SENT);

        clock.now = SENT_AT.plus(Duration.ofHours(72));
        job.expireOverdueMessages();
        assertThat(statusOf(id)).isEqualTo(MessageStatus.SENT);

        clock.now = SENT_AT.plus(Duration.ofHours(72)).plusSeconds(1);
        job.expireOverdueMessages();
        assertThat(statusOf(id)).isEqualTo(MessageStatus.EXPIRED);
    }

    @Test
    void theJobLeavesDeliveredMessagesAndUnknownTimesAlone() {
        long delivered = save(MessageStatus.DELIVERED, SENT_AT);
        long unknownTime = save(MessageStatus.SENT, null);

        clock.now = SENT_AT.plus(Duration.ofDays(365));
        job.expireOverdueMessages();

        assertThat(statusOf(delivered)).isEqualTo(MessageStatus.DELIVERED);
        assertThat(statusOf(unknownTime)).isEqualTo(MessageStatus.SENT);
    }

    @Test
    void anOverdueMessageFetchedBeforeTheJobRunsIsExpiredAndStillReadable() throws Exception {
        long id = save(MessageStatus.SENT, SENT_AT);
        clock.now = SENT_AT.plus(Duration.ofHours(72)).plusSeconds(1);

        fetch("bob@riverside.direct.example", "Passw0rd!1", id); // the sender changes nothing
        assertThat(statusOf(id)).isEqualTo(MessageStatus.SENT);

        for (int attempt = 0; attempt < 2; attempt++) {
            JsonNode message = fetch("erin@lakeside.direct.example", "Passw0rd!3", id);
            assertThat(message.get("status").asText()).isEqualTo("EXPIRED");
            assertThat(message.get("body").asText()).isEqualTo("Text");
            assertThat(message.get("deliveredAt").isNull()).isTrue();
        }
    }

    @Test
    void aMessageFetchedJustInTimeIsDelivered() throws Exception {
        long id = save(MessageStatus.SENT, SENT_AT);
        clock.now = SENT_AT.plus(Duration.ofHours(72));

        JsonNode message = fetch("erin@lakeside.direct.example", "Passw0rd!3", id);

        assertThat(message.get("status").asText()).isEqualTo("DELIVERED");
    }

    private long save(MessageStatus status, Instant sentAt) {
        var message = new MessageEntity();
        message.setFromAddress("bob@riverside.direct.example");
        message.setToAddress("erin@lakeside.direct.example");
        message.setSubject("Subject");
        message.setBody("Text");
        message.setStatus(status);
        message.setSentAt(sentAt);
        return messages.save(message).getId();
    }

    private MessageStatus statusOf(long id) {
        return messages.findById(id).orElseThrow().getStatus();
    }

    private JsonNode fetch(String address, String password, long id) throws Exception {
        String login = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("address", address, "password", password))))
                .andReturn().getResponse().getContentAsString();
        String token = mapper.readTree(login).get("token").asText();
        return mapper.readTree(mvc.perform(get("/messages/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse().getContentAsString());
    }

    @TestConfiguration
    static class TestBeans {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }
}
