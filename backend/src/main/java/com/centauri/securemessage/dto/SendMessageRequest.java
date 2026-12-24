package com.centauri.securemessage.dto;

import com.centauri.securemessage.entity.MessageEntity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** There is deliberately no sender field: the sender is always the signed-in user. */
public record SendMessageRequest(
        @NotBlank @Size(max = 255) String to,
        @NotBlank @Size(max = MessageEntity.SUBJECT_MAX) String subject,
        @NotBlank @Size(max = MessageEntity.BODY_MAX) String body) {
    @Override
    public String toString() {
        return "SendMessageRequest[redacted]";
    }
}
