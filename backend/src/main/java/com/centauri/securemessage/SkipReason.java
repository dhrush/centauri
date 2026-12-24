package com.centauri.securemessage;

/** Why a seed record was not loaded. Only ever logged alongside the record id. */
enum SkipReason {
    MISSING_ID,
    MISSING_ADDRESS,
    DUPLICATE_ADDRESS,
    DUPLICATE_RECORD_ID,
    DUPLICATE_MESSAGE,
    TEST_OR_CANCELLED,
    INVALID_STATUS,
    FIELD_TOO_LONG,
    ALREADY_LOADED
}
