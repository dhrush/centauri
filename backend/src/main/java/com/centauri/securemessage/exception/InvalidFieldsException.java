package com.centauri.securemessage.exception;

import java.util.Map;

/** Input errors keyed by request field. Messages must describe the problem without repeating the value. */
public class InvalidFieldsException extends RuntimeException {
    private final Map<String, String> fields;

    public InvalidFieldsException(Map<String, String> fields) {
        this.fields = Map.copyOf(fields);
    }

    public Map<String, String> fields() {
        return fields;
    }
}
