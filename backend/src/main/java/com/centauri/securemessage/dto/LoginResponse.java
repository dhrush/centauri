package com.centauri.securemessage.dto;

import java.time.Instant;

public record LoginResponse(String token, Instant expiresAt, String address, String displayName) {
    @Override
    public String toString() {
        return "LoginResponse[redacted]";
    }
}
