package com.centauri.securemessage.message;

import com.centauri.securemessage.MessageStatus;
import com.centauri.securemessage.WarningCode;

import java.time.Instant;
import java.util.List;

/**
 * A list row: no body, and the subject is masked. A null name means the address matches no user.
 * A null sentAt with a sentAtText means the recorded time could not be interpreted.
 */
record MessageSummary(Long id, String from, String fromName, String to, String toName, String subject,
                      MessageStatus status, Instant sentAt, String sentAtText, boolean timeUncertain,
                      List<WarningCode> warnings) {
    @Override
    public String toString() {
        return "MessageSummary[id=" + id + "]";
    }
}
