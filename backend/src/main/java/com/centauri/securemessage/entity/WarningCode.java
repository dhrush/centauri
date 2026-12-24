package com.centauri.securemessage.entity;

public enum WarningCode {
    TIME_UNCERTAIN,
    DELIVERY_BEFORE_SENT,
    RECIPIENT_NOT_FOUND,
    UNVERIFIED_SENDER,
    SENDER_DEACTIVATED,
    /** Sender is inactive, but the data cannot show whether the message predates deactivation. */
    SENDER_DEACTIVATION_TIMING_UNKNOWN,
    SSN_IN_SUBJECT,
    CONFLICTING_EXTERNAL_ID,
    MISSING_EXTERNAL_ID,
    /** User record warnings. */
    NO_PASSWORD,
    UNKNOWN_USER_STATUS
}
