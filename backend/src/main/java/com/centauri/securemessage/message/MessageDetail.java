package com.centauri.securemessage.message;

import com.centauri.securemessage.MessageStatus;
import com.centauri.securemessage.WarningCode;

import java.time.Instant;
import java.util.List;

record MessageDetail(Long id, String from, String fromName, String to, String toName, String subject, String body,
                     MessageStatus status, Instant sentAt, String sentAtText, Instant deliveredAt,
                     String deliveredAtText, boolean timeUncertain, List<WarningCode> warnings) {
    @Override
    public String toString() {
        return "MessageDetail[id=" + id + "]";
    }
}
