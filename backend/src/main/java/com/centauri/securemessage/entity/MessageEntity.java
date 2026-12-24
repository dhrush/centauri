package com.centauri.securemessage.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "message")
public class MessageEntity {
    public static final int SUBJECT_MAX = 512;
    public static final int BODY_MAX = 4000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Not unique: conflicting records that share an externalId are all kept and flagged. */
    private String externalId;
    /** Id of the seed record this came from; null for messages created any other way. */
    @Column(unique = true)
    private String seedRecordId;
    private String fromAddress;
    private String toAddress;
    @Column(length = SUBJECT_MAX)
    private String subject;
    @Column(length = BODY_MAX)
    private String body;
    @Enumerated(EnumType.STRING)
    private MessageStatus status;
    private String sentAtText;
    private Instant sentAt;
    private String deliveredAtText;
    private Instant deliveredAt;
    private boolean timeUncertain;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "message_warning", joinColumns = @JoinColumn(name = "message_id"))
    @Column(name = "warning_code")
    @Enumerated(EnumType.STRING)
    private Set<WarningCode> warningCodes = new HashSet<>();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getSeedRecordId() { return seedRecordId; }
    public void setSeedRecordId(String seedRecordId) { this.seedRecordId = seedRecordId; }
    public String getFromAddress() { return fromAddress; }
    public void setFromAddress(String fromAddress) { this.fromAddress = fromAddress; }
    public String getToAddress() { return toAddress; }
    public void setToAddress(String toAddress) { this.toAddress = toAddress; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public MessageStatus getStatus() { return status; }
    public void setStatus(MessageStatus status) { this.status = status; }
    public String getSentAtText() { return sentAtText; }
    public void setSentAtText(String sentAtText) { this.sentAtText = sentAtText; }
    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
    public String getDeliveredAtText() { return deliveredAtText; }
    public void setDeliveredAtText(String deliveredAtText) { this.deliveredAtText = deliveredAtText; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }
    public boolean isTimeUncertain() { return timeUncertain; }
    public void setTimeUncertain(boolean timeUncertain) { this.timeUncertain = timeUncertain; }
    public Set<WarningCode> getWarningCodes() { return warningCodes; }
}
