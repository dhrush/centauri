package com.centauri.securemessage.controller;

import com.centauri.securemessage.MutableClock;
import com.centauri.securemessage.entity.MessageStatus;
import com.centauri.securemessage.repository.MessageRepository;
import com.centauri.securemessage.repository.UserRepository;
import com.centauri.securemessage.seed.SeedLoader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@Import(MessageApiTest.TestBeans.class)
class MessageApiTest {
    private static final String BOB = "bob@riverside.direct.example";
    private static final String ERIN = "erin@lakeside.direct.example";
    private static final String FRANK = "frank@lakeside.direct.example";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired MessageRepository messages;
    @Autowired SeedLoader loader;
    @Autowired MutableClock clock;
    @Autowired PlatformTransactionManager transactions;

    private String bob;
    private String erin;
    private String frank;

    @BeforeEach
    void reseed() throws Exception {
        messages.deleteAll();
        users.deleteAll();
        loader.run();
        clock.now = Instant.parse("2026-12-24T12:00:00Z");
        bob = login(BOB, "Passw0rd!1");
        erin = login(ERIN, "Passw0rd!3");
        frank = login(FRANK, "Passw0rd!4");
    }

    @Test
    void theSenderComesFromTheTokenAndNotTheRequest() throws Exception {
        var response = send(bob, Map.of("to", " ERIN@Lakeside.direct.example ", "subject", "Hello",
                "body", "Text", "from", FRANK, "status", "DELIVERED"));

        assertThat(response.getStatus()).isEqualTo(201);
        JsonNode sent = tree(response);
        assertThat(sent.get("from").asText()).isEqualTo(BOB);
        assertThat(sent.get("to").asText()).isEqualTo(ERIN);
        assertThat(sent.get("status").asText()).isEqualTo("SENT");
        assertThat(sent.get("sentAt").asText()).isEqualTo("2026-12-24T12:00:00Z");
        assertThat(sent.get("deliveredAt").isNull()).isTrue();
    }

    @Test
    void aForbiddenMessageLooksExactlyLikeAMissingOne() throws Exception {
        long id = sendFromBobToErin("Private");

        var forbidden = fetch(frank, "/messages/" + id);
        var missing = fetch(frank, "/messages/999999");
        var notANumber = fetch(frank, "/messages/abc");

        assertThat(forbidden.getStatus()).isEqualTo(404);
        for (var other : List.of(missing, notANumber)) {
            assertThat(other.getStatus()).isEqualTo(404);
            assertThat(other.getContentAsString()).isEqualTo(forbidden.getContentAsString());
            assertThat(other.getHeaderNames()).isEqualTo(forbidden.getHeaderNames());
        }
        assertThat(messages.findById(id).orElseThrow().getStatus()).isEqualTo(MessageStatus.SENT);
    }

    @Test
    void onlyTheRecipientsFirstFetchDelivers() throws Exception {
        long id = sendFromBobToErin("Private");

        fetch(bob, "/messages/" + id);
        fetch(erin, "/messages?box=inbox");
        fetch(bob, "/messages?box=sent");
        assertThat(messages.findById(id).orElseThrow().getStatus()).isEqualTo(MessageStatus.SENT);

        clock.now = clock.now.plus(Duration.ofMinutes(5));
        JsonNode first = tree(fetch(erin, "/messages/" + id));
        assertThat(first.get("status").asText()).isEqualTo("DELIVERED");
        assertThat(first.get("deliveredAt").asText()).isEqualTo("2026-12-24T12:05:00Z");

        clock.now = clock.now.plus(Duration.ofMinutes(5));
        JsonNode second = tree(fetch(erin, "/messages/" + id));
        assertThat(second.get("deliveredAt").asText()).isEqualTo("2026-12-24T12:05:00Z");
        assertThat(second.get("status").asText()).isEqualTo("DELIVERED");
    }

    @Test
    void deliveryNeverOverwritesAnotherStatus() {
        var message = messages.findAllByExternalId("EXT-1002").get(0);
        message.setStatus(MessageStatus.EXPIRED);
        messages.save(message);

        int changed = new TransactionTemplate(transactions)
                .execute(tx -> messages.markDelivered(message.getId(), clock.now, clock.now.toString()));

        assertThat(changed).isZero();
        assertThat(messages.findById(message.getId()).orElseThrow().getStatus()).isEqualTo(MessageStatus.EXPIRED);
    }

    @Test
    void listsOnlyYourOwnMessagesNewestFirstWithUnknownTimesLast() throws Exception {
        long newest = sendFromBobToErin("Newest");

        JsonNode inbox = tree(fetch(bob, "/messages?box=inbox"));
        JsonNode sent = tree(fetch(bob, "/messages?box=sent"));

        assertThat(inbox).allSatisfy(m -> assertThat(m.get("to").asText()).isEqualTo(BOB));
        assertThat(sent).allSatisfy(m -> assertThat(m.get("from").asText()).isEqualTo(BOB));
        assertThat(sent.get(0).get("id").asLong()).isEqualTo(newest);
        assertThat(sent.get(0).get("toName").asText()).isEqualTo("Erin Evans");
        assertThat(sent.get(0).has("body")).isFalse();

        JsonNode last = inbox.get(inbox.size() - 1);
        assertThat(last.get("sentAt").isNull()).isTrue();
        assertThat(last.get("sentAtText").asText()).isEqualTo("2026-11-15");
        List<Instant> times = inbox.findValuesAsText("sentAt").stream()
                .filter(t -> !t.equals("null")).map(Instant::parse).toList();
        assertThat(times).hasSizeGreaterThan(1).isSortedAccordingTo((a, b) -> b.compareTo(a));
    }

    @Test
    void masksSsnsInListsButNotInTheMessageItself() throws Exception {
        send(bob, Map.of("to", ERIN, "subject", "Re 987-65-4321", "body", "Text"));

        String inbox = fetch(erin, "/messages?box=inbox").getContentAsString();
        assertThat(inbox).doesNotContain("987-65-4321").contains("Re ***-**-****", "SSN_IN_SUBJECT");

        String bobInbox = fetch(bob, "/messages?box=inbox").getContentAsString();
        assertThat(bobInbox).doesNotContain("123-45-6789");
        long seeded = messages.findAllByExternalId("EXT-1008").get(0).getId();
        assertThat(fetch(bob, "/messages/" + seeded).getContentAsString()).contains("123-45-6789");
    }

    @Test
    void rejectsBadInputByField() throws Exception {
        JsonNode empty = rejected(Map.of());
        assertThat(empty.fieldNames()).toIterable().containsExactlyInAnyOrder("to", "subject", "body");

        JsonNode tooLong = rejected(Map.of("to", "nobody@x.example",
                "subject", "s".repeat(513), "body", "b".repeat(4001)));
        assertThat(tooLong.fieldNames()).toIterable().containsExactlyInAnyOrder("to", "subject", "body");

        String unknown = rejected(Map.of("to", "nobody@x.example", "subject", "s", "body", "b"))
                .get("to").asText();
        String deactivated = rejected(Map.of("to", "carol@riverside.direct.example", "subject", "s", "body", "b"))
                .get("to").asText();
        assertThat(deactivated).isEqualTo(unknown);
        assertThat(rejected(Map.of("to", BOB, "subject", "s", "body", "b")).has("to")).isTrue();

        var badBox = fetch(bob, "/messages?box=all");
        assertThat(badBox.getStatus()).isEqualTo(400);
        assertThat(tree(badBox).get("fields").has("box")).isTrue();
        assertThat(messages.count()).isEqualTo(11);
    }

    @Test
    void logsNoMessageContent(CapturedOutput output) throws Exception {
        long id = sendFromBobToErin("Zebra-subject");
        fetch(erin, "/messages/" + id);
        fetch(erin, "/messages?box=inbox");
        rejected(Map.of("to", "nobody@x.example", "subject", "Zebra-subject", "body", "Zebra-body"));
        perform(bob, post("/messages").contentType(MediaType.APPLICATION_JSON).content("{\"body\":Zebra-broken"));

        assertThat(output).doesNotContain("Zebra", bob, erin);
    }

    private long sendFromBobToErin(String subject) throws Exception {
        return tree(send(bob, Map.of("to", ERIN, "subject", subject, "body", "Zebra-body"))).get("id").asLong();
    }

    private JsonNode rejected(Map<String, String> request) throws Exception {
        var response = send(bob, request);
        assertThat(response.getStatus()).isEqualTo(400);
        return tree(response).get("fields");
    }

    private MockHttpServletResponse send(String token, Map<String, String> request) throws Exception {
        return perform(token, post("/messages").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request)));
    }

    private MockHttpServletResponse fetch(String token, String url) throws Exception {
        return perform(token, get(url));
    }

    private MockHttpServletResponse perform(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }

    private JsonNode tree(MockHttpServletResponse response) throws Exception {
        return mapper.readTree(response.getContentAsString());
    }

    private String login(String address, String password) throws Exception {
        var response = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("address", address, "password", password))))
                .andReturn().getResponse();
        return tree(response).get("token").asText();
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
