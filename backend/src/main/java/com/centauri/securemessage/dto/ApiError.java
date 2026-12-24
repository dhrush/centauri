package com.centauri.securemessage.dto;

import java.util.Map;

public record ApiError(String message, Map<String, String> fields) {
}
