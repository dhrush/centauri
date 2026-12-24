package com.centauri.securemessage.service;

import com.centauri.securemessage.dto.MessageDetail;
import com.centauri.securemessage.dto.MessageSummary;
import com.centauri.securemessage.dto.SendMessageRequest;
import com.centauri.securemessage.entity.MessageEntity;
import com.centauri.securemessage.entity.MessageStatus;
import com.centauri.securemessage.entity.UserEntity;
import com.centauri.securemessage.entity.UserStatus;
import com.centauri.securemessage.entity.WarningCode;
import com.centauri.securemessage.exception.InvalidFieldsException;
import com.centauri.securemessage.exception.MessageNotFoundException;
import com.centauri.securemessage.repository.MessageRepository;
import com.centauri.securemessage.repository.UserRepository;
import com.centauri.securemessage.util.Addresses;
import com.centauri.securemessage.util.Ssn;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MessageService {
    /** Newest first. Messages with no usable sent time cannot be placed, so they go last. */
    private static final Comparator<MessageEntity> NEWEST_FIRST = Comparator
            .comparing(MessageEntity::getSentAt, Comparator.nullsLast(Comparator.<Instant>reverseOrder()))
            .thenComparing(MessageEntity::getId, Comparator.reverseOrder());

    private final MessageRepository messages;
    private final UserRepository users;
    private final Clock clock;
    private final ExpiryPolicy expiry;

    public MessageService(MessageRepository messages, UserRepository users, Clock clock, ExpiryPolicy expiry) {
        this.messages = messages;
        this.users = users;
        this.clock = clock;
        this.expiry = expiry;
    }

    /**
     * @param errors problems already found with the request; the recipient check adds to them so the caller
     *               gets every field error at once
     */
    @Transactional
    public MessageDetail send(String userId, SendMessageRequest request, Map<String, String> errors) {
        UserEntity sender = user(userId);
        Map<String, String> fields = new LinkedHashMap<>(errors);
        String to = Addresses.normalize(request.to());
        if (!fields.containsKey("to")) {
            if (to.equals(sender.getAddress())) {
                fields.put("to", "must be another user");
            } else if (users.findByAddress(to).filter(u -> u.getStatus() == UserStatus.ACTIVE).isEmpty()) {
                // One message for unknown and deactivated recipients.
                fields.put("to", "is not an active user");
            }
        }
        if (!fields.isEmpty()) {
            throw new InvalidFieldsException(fields);
        }

        Instant now = now();
        var message = new MessageEntity();
        message.setFromAddress(sender.getAddress());
        message.setToAddress(to);
        message.setSubject(request.subject());
        message.setBody(request.body());
        message.setStatus(MessageStatus.SENT);
        message.setSentAt(now);
        message.setSentAtText(now.toString());
        if (Ssn.isIn(request.subject())) {
            message.getWarningCodes().add(WarningCode.SSN_IN_SUBJECT);
        }
        return detail(messages.save(message));
    }

    @Transactional(readOnly = true)
    public List<MessageSummary> list(String userId, Box box) {
        String address = user(userId).getAddress();
        List<MessageEntity> found = box == Box.INBOX
                ? messages.findAllByToAddress(address)
                : messages.findAllByFromAddress(address);
        Map<String, String> names = users.findAll().stream()
                .filter(u -> u.getDisplayName() != null)
                .collect(Collectors.toMap(UserEntity::getAddress, UserEntity::getDisplayName));
        return found.stream()
                .sorted(NEWEST_FIRST)
                .map(m -> new MessageSummary(m.getId(), m.getFromAddress(), names.get(m.getFromAddress()),
                        m.getToAddress(), names.get(m.getToAddress()), Ssn.mask(m.getSubject()), m.getStatus(),
                        m.getSentAt(), m.getSentAtText(), m.isTimeUncertain(), warnings(m)))
                .toList();
    }

    /**
     * The recipient's first successful call marks the message delivered, or expired if it is already overdue.
     * Either way it is returned in full. Nobody else's call changes it.
     */
    @Transactional
    public MessageDetail open(String userId, long messageId) {
        String address = user(userId).getAddress();
        MessageEntity message = messages.findById(messageId)
                .filter(m -> address.equals(m.getToAddress()) || address.equals(m.getFromAddress()))
                .orElseThrow(MessageNotFoundException::new);
        if (address.equals(message.getToAddress()) && message.getStatus() == MessageStatus.SENT) {
            Instant now = now();
            // Expire first, so an overdue message is never delivered just because the job has not run yet.
            if (messages.expireIfSentBefore(messageId, expiry.cutoff()) == 0) {
                messages.markDelivered(messageId, now, now.toString());
            }
            // Read again: another request may have changed the status first.
            message = messages.findById(messageId).orElseThrow(MessageNotFoundException::new);
        }
        return detail(message);
    }

    private MessageDetail detail(MessageEntity m) {
        Function<String, String> name = address -> address == null ? null
                : users.findByAddress(address).map(UserEntity::getDisplayName).orElse(null);
        return new MessageDetail(m.getId(), m.getFromAddress(), name.apply(m.getFromAddress()),
                m.getToAddress(), name.apply(m.getToAddress()), m.getSubject(), m.getBody(), m.getStatus(),
                m.getSentAt(), m.getSentAtText(), m.getDeliveredAt(), m.getDeliveredAtText(),
                m.isTimeUncertain(), warnings(m));
    }

    private static List<WarningCode> warnings(MessageEntity message) {
        return message.getWarningCodes().stream().sorted().toList();
    }

    private UserEntity user(String userId) {
        // The security filter has already confirmed that this user exists and is active.
        return users.findById(userId).orElseThrow();
    }

    /** Microseconds, the precision the database keeps, so a time reads back exactly as it was returned. */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    public enum Box {
        INBOX,
        SENT
    }
}
