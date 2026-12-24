package com.centauri.securemessage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

@Component
public class SeedLoader implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(SeedLoader.class);
    private final ObjectMapper mapper;
    private final UserRepository users;
    private final MessageRepository messages;

    public SeedLoader(ObjectMapper mapper, UserRepository users, MessageRepository messages) {
        this.mapper = mapper;
        this.users = users;
        this.messages = messages;
    }

    @Override
    public void run(String... args) throws Exception {
        loadUsers();
        loadMessages();
    }

    void loadUsers() throws Exception {
        var encoder = new BCryptPasswordEncoder();
        try (InputStream input = new ClassPathResource("seed/users.json").getInputStream()) {
            JsonNode records = mapper.readTree(input);
            for (JsonNode record : records) {
                String id = record.path("id").asText();
                String address = normalize(record.path("address").asText());
                UserEntity user = users.findById(id).orElseGet(UserEntity::new);
                user.setId(id);
                user.setDisplayName(record.path("displayName").asText(null));
                user.setAddress(address);
                user.setOrg(record.path("org").asText(null));
                user.setStatus(UserStatus.valueOf(record.path("status").asText("INACTIVE")));
                user.setPasswordHash(encoder.encode(record.path("devPassword").asText()));
                users.save(user);
                log.info("seed record={} warningCodes=[]", id);
            }
        }
    }

    void loadMessages() throws Exception {
        try (InputStream input = new ClassPathResource("seed/messages.json").getInputStream()) {
            JsonNode records = mapper.readTree(input);
            for (JsonNode record : records) {
                String id = record.path("id").asText();
                if (record.path("test").asBoolean(false)
                        || "CANCELLED".equalsIgnoreCase(record.path("status").asText())) {
                    log.info("seed record={} warningCodes=[record cancelled]", id);
                    continue;
                }

                String externalId = record.path("externalId").asText();
                String from = normalize(record.path("from").asText());
                String to = normalize(record.path("to").asText());
                String subject = record.path("subject").asText(null);
                String body = record.hasNonNull("body") ? record.path("body").asText() : null;

                var duplicate = messages.findByExternalId(externalId);
                if (duplicate.isPresent()) {
                    log.info("seed record={} warningCodes=[duplicate externalId]", id);
                    continue;
                }

                MessageEntity message = new MessageEntity();
                message.setExternalId(externalId);
                message.setFromAddress(from);
                message.setToAddress(to);
                message.setSubject(subject);
                message.setBody(body);
                message.setStatus(MessageStatus.valueOf(record.path("status").asText("SENT")));

                String sentText = record.path("sentAt").asText(null);
                String deliveredText = record.has("deliveredAt") && !record.get("deliveredAt").isNull()
                        ? record.get("deliveredAt").asText() : null;
                message.setSentAtText(sentText);
                message.setDeliveredAtText(deliveredText);

                Instant sent = parseInstant(sentText);
                Instant delivered = parseInstant(deliveredText);
                message.setSentAt(sent);
                message.setDeliveredAt(delivered);
                if (sent == null || deliveredText != null && delivered == null) {
                    message.setTimeUncertain(true);
                    message.getWarningCodes().add("time uncertain");
                }

                if (!users.findByAddress(to).isPresent()) {
                    message.getWarningCodes().add("recipient not found");
                }
                var sender = users.findByAddress(from);
                if (sender.isEmpty()) {
                    message.getWarningCodes().add("unverified sender");
                } else if (sender.get().getStatus() == UserStatus.INACTIVE) {
                    message.getWarningCodes().add("sender deactivated");
                }
                if (subject != null && subject.matches("(?i).*\\d{3}-\\d{2}-\\d{4}.*")) {
                    message.getWarningCodes().add("subject SSN masked");
                }
                if (sent != null && delivered != null && delivered.isBefore(sent)) {
                    message.getWarningCodes().add("delivery time before sent");
                }

                messages.save(message);
                log.info("seed record={} warningCodes={}", id, message.getWarningCodes().stream().sorted().toList());
            }
        }
    }

    static String normalize(String address) {
        return address == null ? null : address.trim().toLowerCase(Locale.ROOT);
    }

    private Instant parseInstant(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            if (text.matches("^\\d{4}-\\d{2}-\\d{2}T.*Z$")) {
                return Instant.parse(text);
            }
            return OffsetDateTime.parse(text).toInstant();
        } catch (Exception ignored) {
            return null;
        }
    }
}
