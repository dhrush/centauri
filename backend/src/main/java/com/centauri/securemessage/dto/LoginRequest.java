package com.centauri.securemessage.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 72 is the most BCrypt reads from a password. */
public record LoginRequest(@NotBlank @Size(max = 255) String address, @NotBlank @Size(max = 72) String password) {
    @Override
    public String toString() {
        return "LoginRequest[redacted]";
    }
}
