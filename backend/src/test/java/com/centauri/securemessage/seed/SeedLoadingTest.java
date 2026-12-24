package com.centauri.securemessage.seed;

import com.centauri.securemessage.entity.MessageEntity;
import com.centauri.securemessage.entity.MessageStatus;
import com.centauri.securemessage.entity.UserStatus;
import com.centauri.securemessage.repository.MessageRepository;
import com.centauri.securemessage.repository.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.io.IOException;

import static com.centauri.securemessage.entity.WarningCode.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class SeedLoadingTest {
    @Autowired UserRepository users;
    @Autowired MessageRepository messages;
    @Autowired SeedLoader loader;
    @Autowired ObjectMapper mapper;

    @BeforeEach
    void emptyDatabase() {
        messages.deleteAll();
        users.deleteAll();
    }

    @Test
    void loadsTheSeedFiles() throws Exception {
        loader.run();

        assertThat(users.count()).isEqualTo(4);
        assertThat(users.findByAddress("frank@lakeside.direct.example")).isPresent();
        var bob = users.findByAddress("bob@riverside.direct.example").orElseThrow();
        assertThat(new BCryptPasswordEncoder().matches("Passw0rd!1", bob.getPasswordHash())).isTrue();

        assertThat(messages.count()).isEqualTo(11); // 13 records, one duplicate and one cancelled
        assertThat(messages.findAllByExternalId("EXT-1006")).isEmpty();
        assertThat(only("EXT-1001").getStatus()).isEqualTo(MessageStatus.DELIVERED);
        assertThat(only("EXT-1001").getWarningCodes()).isEmpty();
        assertThat(only("EXT-1004").getWarningCodes()).containsExactly(RECIPIENT_NOT_FOUND);
        assertThat(only("EXT-1005").getWarningCodes()).containsExactly(SENDER_DEACTIVATED);
        assertThat(only("EXT-1007").getWarningCodes()).containsExactly(TIME_UNCERTAIN);
        assertThat(only("EXT-1007").getSentAtText()).isEqualTo("2026-11-15");
        assertThat(only("EXT-1007").getSentAt()).isNull();
        assertThat(only("EXT-1007").getDeliveredAt()).isNull();
        assertThat(only("EXT-1008").getWarningCodes()).containsExactly(SSN_IN_SUBJECT);
        assertThat(only("EXT-1011").getBody()).isNull();
        assertThat(only("EXT-1012").getWarningCodes()).containsExactly(DELIVERY_BEFORE_SENT);
        assertThat(only("EXT-1013").getWarningCodes()).containsExactly(UNVERIFIED_SENDER);
    }

    @Test
    void loadingTwiceCreatesNoDuplicates() throws Exception {
        loader.run();
        loader.run();

        assertThat(users.count()).isEqualTo(4);
        assertThat(messages.count()).isEqualTo(11);
    }

    @Test
    void logsNoContentAddressesOrPasswords(CapturedOutput output) throws Exception {
        loader.run();

        assertThat(output).contains("seed record=m-008");
        for (JsonNode user : loader.read("seed/users.json")) {
            assertThat(output).doesNotContain(user.path("devPassword").asText());
        }
        for (JsonNode message : loader.read("seed/messages.json")) {
            assertThat(output).doesNotContain(message.path("subject").asText());
            if (message.hasNonNull("body")) {
                assertThat(output).doesNotContain(message.path("body").asText());
            }
        }
        assertThat(output).doesNotContain("@riverside", "@lakeside", "123-45-6789");
    }

    @Test
    void keepsTheDeliveredCopyWhateverTheOrder() throws Exception {
        loader.loadMessages(json("""
                [{"id":"a","externalId":"X","status":"SENT","body":"same"},
                 {"id":"b","externalId":"X","status":"DELIVERED","body":"same"}]"""));

        assertThat(only("X").getStatus()).isEqualTo(MessageStatus.DELIVERED);
        assertThat(only("X").getSeedRecordId()).isEqualTo("b");
    }

    @Test
    void keepsAndFlagsDifferentMessagesThatShareAnExternalId() throws Exception {
        loader.loadMessages(json("""
                [{"id":"a","externalId":"X","status":"SENT","body":"one"},
                 {"id":"b","externalId":"X","status":"SENT","body":"two"}]"""));

        assertThat(messages.findAllByExternalId("X")).hasSize(2)
                .allSatisfy(m -> assertThat(m.getWarningCodes()).contains(CONFLICTING_EXTERNAL_ID));
    }

    @Test
    void flagsADeactivatedSenderOnlyWhenSentAfterDeactivation() throws Exception {
        loader.loadUsers(json("""
                [{"id":"u","address":"c@x.example","status":"INACTIVE","deactivatedAt":"2026-10-01"}]"""));
        loader.loadMessages(json("""
                [{"id":"before","externalId":"B","from":"c@x.example","status":"SENT","sentAt":"2026-09-30T12:00:00Z"},
                 {"id":"same","externalId":"S","from":"c@x.example","status":"SENT","sentAt":"2026-10-01T12:00:00Z"},
                 {"id":"after","externalId":"A","from":"c@x.example","status":"SENT","sentAt":"2026-10-02T12:00:00Z"}]"""));

        assertThat(only("B").getWarningCodes())
                .doesNotContain(SENDER_DEACTIVATED, SENDER_DEACTIVATION_TIMING_UNKNOWN);
        assertThat(only("S").getWarningCodes()).contains(SENDER_DEACTIVATION_TIMING_UNKNOWN);
        assertThat(only("A").getWarningCodes()).contains(SENDER_DEACTIVATED);
    }

    @Test
    void usersWithMissingFieldsNeverGetAccess() throws Exception {
        loader.loadUsers(json("""
                [{"id":"no-password","address":"a@x.example","status":"ACTIVE"},
                 {"id":"blank-password","address":"b@x.example","status":"ACTIVE","devPassword":""},
                 {"id":"no-status","address":"c@x.example","devPassword":"pw"},
                 {"id":"no-address","status":"ACTIVE","devPassword":"pw"},
                 {"id":"taken","address":" A@X.example ","status":"ACTIVE","devPassword":"pw"}]"""));

        assertThat(users.count()).isEqualTo(3);
        assertThat(users.findById("no-password").orElseThrow().getPasswordHash()).isNull();
        assertThat(users.findById("blank-password").orElseThrow().getPasswordHash()).isNull();
        assertThat(users.findById("no-status").orElseThrow().getStatus()).isEqualTo(UserStatus.INACTIVE);
    }

    @Test
    void messagesWithMissingFieldsAreNotFilledWithPlaceholders() throws Exception {
        loader.loadMessages(json("""
                [{"id":"a","externalId":null,"from":null,"status":"SENT"},
                 {"id":"b","status":"SENT"}]"""));

        assertThat(messages.findAll()).hasSize(2).allSatisfy(m -> {
            assertThat(m.getExternalId()).isNull();
            assertThat(m.getFromAddress()).isNull();
            assertThat(m.getToAddress()).isNull();
            assertThat(m.getWarningCodes())
                    .contains(MISSING_EXTERNAL_ID, UNVERIFIED_SENDER, RECIPIENT_NOT_FOUND, TIME_UNCERTAIN);
        });
    }

    @Test
    void skipsUnusableRecordsAndCarriesOn() throws Exception {
        loader.loadMessages(json("""
                [{"id":"bad-status","externalId":"1","status":"LOST"},
                 {"id":"no-status","externalId":"2"},
                 {"id":"long-body","externalId":"3","status":"SENT","body":"%s"},
                 {"externalId":"4","status":"SENT"},
                 {"id":"good","externalId":"5","status":"SENT"}]""".formatted("x".repeat(4001))));

        assertThat(messages.findAll()).extracting(MessageEntity::getExternalId).containsExactly("5");
    }

    @Test
    void anUnreadableSeedFileIsReportedWithoutQuotingIt() {
        assertThatThrownBy(() -> loader.read("invalid-seed.json"))
                .hasMessageContaining("invalid-seed.json is not valid JSON")
                .hasNoCause()
                .message().doesNotContain("Zebra");
    }

    private MessageEntity only(String externalId) {
        var found = messages.findAllByExternalId(externalId);
        assertThat(found).hasSize(1);
        return found.get(0);
    }

    private JsonNode json(String text) throws IOException, JsonProcessingException {
        return mapper.readTree(text);
    }
}
