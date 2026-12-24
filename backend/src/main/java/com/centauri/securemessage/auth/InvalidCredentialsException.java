package com.centauri.securemessage.auth;

/** The one failure for every rejected login, so callers cannot tell the reasons apart. */
class InvalidCredentialsException extends RuntimeException {
}
