package com.centauri.securemessage.seed;

import com.centauri.securemessage.entity.MessageEntity;
import com.centauri.securemessage.entity.MessageStatus;
import com.centauri.securemessage.entity.UserEntity;
import com.centauri.securemessage.entity.UserStatus;
import com.centauri.securemessage.entity.WarningCode;
import com.centauri.securemessage.repository.MessageRepository;
import com.centauri.securemessage.repository.UserRepository;
import com.centauri.securemessage.util.Addresses;
import com.centauri.securemessage.util.Ssn;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Loads the seed files. Records are treated as untrusted: a bad record is skipped or flagged rather than
 * stopping startup, and only record ids and codes are logged.
 */
@Component
public class SeedLoader implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(SeedLoader.class);
    /** Default column length for ids and addresses. */
    private static final int TEXT_MAX = 255;

    private final ObjectMapper mapper;
    private final UserRepository users;
    private final MessageRepository messages;
    private final PasswordEncoder encoder;

    public SeedLoader(ObjectMapper mapper, UserRepository users, MessageRepository messages,
                      PasswordEncoder encoder) {
        this.mapper = mapper;
        this.users = users;
        this.messages = messages;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) throws IOException {
        loadUsers(read("seed/users.json"));
        loadMessages(read("seed/messages.json"));
    }

    JsonNode read(String path) throws IOException {
        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return mapper.readTree(input);
        } catch (JsonProcessingException e) {
            // The parser's message quotes the file, so it must not be passed on as the cause.
            throw new IllegalStateException(
                    path + " is not valid JSON near line " + e.getLocation().getLineNr());
        }
    }

    void loadUsers(JsonNode records) {
        for (JsonNode record : records) {
            String id = text(record, "id");
            String address = Addresses.normalize(text(record, "address"));
            if (id == null) {
                skip(id, SkipReason.MISSING_ID);
                continue;
            }
            if (address == null) {
                skip(id, SkipReason.MISSING_ADDRESS);
                continue;
            }
            String displayName = text(record, "displayName");
            String org = text(record, "org");
            if (tooLong(TEXT_MAX, id, address, displayName, org)) {
                skip(id, SkipReason.FIELD_TOO_LONG);
                continue;
            }
            if (users.findByAddress(address).filter(other -> !other.getId().equals(id)).isPresent()) {
                skip(id, SkipReason.DUPLICATE_ADDRESS);
                continue;
            }

            var warnings = EnumSet.noneOf(WarningCode.class);
            UserEntity user = users.findById(id).orElseGet(UserEntity::new);
            user.setId(id);
            user.setDisplayName(displayName);
            user.setAddress(address);
            user.setOrg(org);

            UserStatus status = parseEnum(UserStatus.class, text(record, "status"));
            if (status == null) {
                warnings.add(WarningCode.UNKNOWN_USER_STATUS);
                status = UserStatus.INACTIVE;
            }
            user.setStatus(status);
            user.setDeactivatedOn(parseDate(text(record, "deactivatedAt")));

            // No hash means no password can ever match. Never trim or default a password.
            JsonNode password = record.path("devPassword");
            if (password.isTextual() && !password.textValue().isBlank()) {
                user.setPasswordHash(encoder.encode(password.textValue()));
            } else {
                user.setPasswordHash(null);
                warnings.add(WarningCode.NO_PASSWORD);
            }
            users.save(user);
            log.info("seed record={} warningCodes={}", id, warnings);
        }
    }

    void loadMessages(JsonNode records) {
        // Group exact copies first, so the choice between them does not depend on file order.
        Map<Content, List<Candidate>> groups = new LinkedHashMap<>();
        Set<String> seenIds = new HashSet<>();
        for (JsonNode record : records) {
            String id = text(record, "id");
            if (id == null) {
                skip(id, SkipReason.MISSING_ID);
                continue;
            }
            if (!seenIds.add(id)) {
                skip(id, SkipReason.DUPLICATE_RECORD_ID);
                continue;
            }
            if (record.path("test").asBoolean(false) || "CANCELLED".equalsIgnoreCase(text(record, "status"))) {
                skip(id, SkipReason.TEST_OR_CANCELLED);
                continue;
            }
            MessageStatus status = parseEnum(MessageStatus.class, text(record, "status"));
            if (status == null) {
                skip(id, SkipReason.INVALID_STATUS);
                continue;
            }
            var content = new Content(
                    text(record, "externalId"),
                    Addresses.normalize(text(record, "from")),
                    Addresses.normalize(text(record, "to")),
                    text(record, "subject"),
                    text(record, "body"),
                    text(record, "sentAt"),
                    null);
            String deliveredAt = text(record, "deliveredAt");
            if (tooLong(TEXT_MAX, id, content.externalId(), content.from(), content.to(), content.sentAt(), deliveredAt)
                    || tooLong(MessageEntity.SUBJECT_MAX, content.subject())
                    || tooLong(MessageEntity.BODY_MAX, content.body())) {
                skip(id, SkipReason.FIELD_TOO_LONG);
                continue;
            }
            // Without an externalId there is nothing to say two records are the same message.
            var key = content.externalId() == null ? content.onlyFor(id) : content;
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(new Candidate(id, status, deliveredAt));
        }

        Map<String, Integer> versions = new HashMap<>();
        groups.keySet().stream()
                .map(Content::externalId)
                .filter(Objects::nonNull)
                .forEach(externalId -> versions.merge(externalId, 1, Integer::sum));

        groups.forEach((content, copies) -> {
            // Most advanced status wins (DELIVERED over SENT), then the lowest record id.
            copies.sort(Comparator.comparingInt((Candidate c) -> rank(c.status())).reversed()
                    .thenComparing(Candidate::id));
            Candidate kept = copies.get(0);
            copies.stream().skip(1).forEach(copy -> skip(copy.id(), SkipReason.DUPLICATE_MESSAGE));
            if (copies.stream().anyMatch(copy -> messages.existsBySeedRecordId(copy.id()))) {
                skip(kept.id(), SkipReason.ALREADY_LOADED);
                return;
            }
            save(content, kept, versions.getOrDefault(content.externalId(), 0) > 1);
        });
    }

    private void save(Content content, Candidate record, boolean conflicting) {
        MessageEntity message = new MessageEntity();
        message.setSeedRecordId(record.id());
        message.setExternalId(content.externalId());
        message.setFromAddress(content.from());
        message.setToAddress(content.to());
        message.setSubject(content.subject());
        message.setBody(content.body());
        message.setStatus(record.status());
        message.setSentAtText(content.sentAt());
        message.setDeliveredAtText(record.deliveredAt());

        Instant sent = parseInstant(content.sentAt());
        Instant delivered = parseInstant(record.deliveredAt());
        message.setSentAt(sent);
        message.setDeliveredAt(delivered);

        Set<WarningCode> warnings = message.getWarningCodes();
        if (sent == null || record.deliveredAt() != null && delivered == null) {
            message.setTimeUncertain(true);
            warnings.add(WarningCode.TIME_UNCERTAIN);
        }
        if (sent != null && delivered != null && delivered.isBefore(sent)) {
            warnings.add(WarningCode.DELIVERY_BEFORE_SENT);
        }
        if (content.to() == null || users.findByAddress(content.to()).isEmpty()) {
            warnings.add(WarningCode.RECIPIENT_NOT_FOUND);
        }
        var sender = content.from() == null ? null : users.findByAddress(content.from()).orElse(null);
        if (sender == null) {
            warnings.add(WarningCode.UNVERIFIED_SENDER);
        } else if (sender.getStatus() == UserStatus.INACTIVE) {
            LocalDate sentOn = sent != null
                    ? LocalDate.ofInstant(sent, ZoneOffset.UTC)
                    : parseDate(content.sentAt());
            LocalDate deactivatedOn = sender.getDeactivatedOn();
            // deactivatedAt is a bare date, so a message sent that same day could be either side of it.
            if (sentOn == null || deactivatedOn == null || sentOn.equals(deactivatedOn)) {
                warnings.add(WarningCode.SENDER_DEACTIVATION_TIMING_UNKNOWN);
            } else if (sentOn.isAfter(deactivatedOn)) {
                warnings.add(WarningCode.SENDER_DEACTIVATED);
            }
        }
        if (Ssn.isIn(content.subject())) {
            warnings.add(WarningCode.SSN_IN_SUBJECT);
        }
        if (content.externalId() == null) {
            warnings.add(WarningCode.MISSING_EXTERNAL_ID);
        }
        if (conflicting) {
            warnings.add(WarningCode.CONFLICTING_EXTERNAL_ID);
        }

        messages.save(message);
        log.info("seed record={} warningCodes={}", record.id(), warnings.stream().sorted().toList());
    }

    private static void skip(String id, SkipReason reason) {
        log.info("seed record={} skipped={}", id, reason);
    }

    /** The field's string value, or null if it is missing, JSON null, blank or not a string. */
    private static String text(JsonNode record, String field) {
        JsonNode value = record.path(field);
        return value.isTextual() && !value.textValue().isBlank() ? value.textValue() : null;
    }

    private static boolean tooLong(int max, String... values) {
        for (String value : values) {
            if (value != null && value.length() > max) return true;
        }
        return false;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String name) {
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(name)) return constant;
        }
        return null;
    }

    private static int rank(MessageStatus status) {
        return switch (status) {
            case DELIVERED -> 2;
            case EXPIRED -> 1;
            case SENT, CANCELLED -> 0;
        };
    }

    /** Only timestamps with an explicit zone or offset are accepted; nothing is assumed. */
    private static Instant parseInstant(String text) {
        if (text == null) return null;
        try {
            return OffsetDateTime.parse(text).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static LocalDate parseDate(String text) {
        if (text == null) return null;
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** What makes two records the same message. recordId is set only to keep a record from matching others. */
    private record Content(String externalId, String from, String to, String subject, String body, String sentAt,
                           String recordId) {
        Content onlyFor(String id) {
            return new Content(externalId, from, to, subject, body, sentAt, id);
        }
    }

    private record Candidate(String id, MessageStatus status, String deliveredAt) {
    }
}
