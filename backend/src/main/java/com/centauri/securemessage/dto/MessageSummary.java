package com.centauri.securemessage.dto;

import com.centauri.securemessage.entity.MessageStatus;
import com.centauri.securemessage.entity.WarningCode;


import java.time.Instant;
import java.util.List;

/**
 * A list row: no body, and the subject is masked. A null name means the address matches no user.
 * A null sentAt with a sentAtText means the recorded time could not be interpreted.
 */
public record MessageSummary(Long id, String from, String fromName, String to, String toName, String subject,
                      MessageStatus status, Instant sentAt, String sentAtText, boolean timeUncertain,
                      List<WarningCode> warnings) {
    @Override
    public String toString() {
        return "MessageSummary[id=" + id + "]";
    }
}
