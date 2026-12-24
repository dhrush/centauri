package com.centauri.securemessage.dto;

import com.centauri.securemessage.entity.MessageStatus;
import com.centauri.securemessage.entity.WarningCode;


import java.time.Instant;
import java.util.List;

public record MessageDetail(Long id, String from, String fromName, String to, String toName, String subject, String body,
                     MessageStatus status, Instant sentAt, String sentAtText, Instant deliveredAt,
                     String deliveredAtText, boolean timeUncertain, List<WarningCode> warnings) {
    @Override
    public String toString() {
        return "MessageDetail[id=" + id + "]";
    }
}
