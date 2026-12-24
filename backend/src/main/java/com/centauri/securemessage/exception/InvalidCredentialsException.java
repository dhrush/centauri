package com.centauri.securemessage.exception;

/** The one failure for every rejected login, so callers cannot tell the reasons apart. */
public class InvalidCredentialsException extends RuntimeException {
}
