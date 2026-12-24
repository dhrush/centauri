package com.centauri.securemessage.util;

import java.util.Locale;

/** The one form addresses are stored and compared in. */
public final class Addresses {
    private Addresses() {
    }

    public static String normalize(String address) {
        return address == null ? null : address.trim().toLowerCase(Locale.ROOT);
    }
}
