package com.centauri.securemessage.util;

import java.util.regex.Pattern;

/** Detects and masks US Social Security numbers written as 123-45-6789. Other spellings are not recognised. */
public final class Ssn {
    private static final Pattern PATTERN = Pattern.compile("\\d{3}-\\d{2}-\\d{4}");

    private Ssn() {
    }

    public static boolean isIn(String text) {
        return text != null && PATTERN.matcher(text).find();
    }

    public static String mask(String text) {
        return text == null ? null : PATTERN.matcher(text).replaceAll("***-**-****");
    }
}
