package com.davidebove.android.accessibilitylogger;

import java.util.regex.Pattern;

/** Minimize credential exposure; Android/system redactions still apply independently. */
final class NotificationText {
    private static final Pattern CODE = Pattern.compile(
            "\\b(?:otp|2fa|one.time|verification code|security code|login code|"
            + "c[oó]digo de (?:verificaci[oó]n|seguridad|acceso)|"
            + "contrase[nñ]a|password|passcode)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    static String clip(CharSequence text, int max) {
        if (text == null) return "";
        String value = text.toString();
        int end = value.offsetByCodePoints(0, Math.min(max, value.codePointCount(0, value.length())));
        return value.substring(0, end);
    }

    static boolean looksLikeCredential(String title, String text) {
        return CODE.matcher(title).find() || CODE.matcher(text).find();
    }
}
