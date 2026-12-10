package com.cmein.qrcode;

import android.text.InputType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What each kind of code is made of: the fields to ask for, how to tell a good
 * answer from a bad one, and how the answers are assembled into the string that
 * goes inside the QR code.
 *
 * <p>The formats are the de facto ones that phone cameras and scanner apps act
 * on: WIFI for a network, tel, SMSTO, MAILTO and MECARD for a contact. The
 * reserved characters in each are escaped here, which is the part that quietly
 * breaks a code when it is skipped.
 */
final class Payload {

    /** The kinds of code on offer, in the order they appear on screen. */
    enum Kind {
        LINK("Link", "Website or link"),
        TEXT("Text", "Plain text"),
        WIFI("Wi-Fi", "Wi-Fi network"),
        PHONE("Phone", "Phone number"),
        SMS("SMS", "Text message"),
        EMAIL("Email", "Email message"),
        CONTACT("Contact", "Contact card");

        /** Short enough for the chip. */
        final String chip;
        /** The full name, used as the form heading. */
        final String title;

        Kind(String chip, String title) {
            this.chip = chip;
            this.title = title;
        }
    }

    /** How a field is presented and what the keyboard should offer. */
    enum Shape { LINE, PARAGRAPH, CHOICE, SWITCH }

    /** The rule a field's value has to satisfy before a code is drawn. */
    enum Check { ANY, REQUIRED, WEB_ADDRESS, PHONE_NUMBER, EMAIL_ADDRESS, SSID, WIFI_KEY }

    /** One question on the form. */
    static final class Field {
        final String key, label, hint, helper;
        final Shape shape;
        final Check check;
        final int inputType;
        /** For a CHOICE: what the person sees, and what goes into the payload. */
        final String[] labels, values;

        private Field(String key, String label, String hint, String helper, Shape shape,
                      Check check, int inputType, String[] labels, String[] values) {
            this.key = key;
            this.label = label;
            this.hint = hint;
            this.helper = helper;
            this.shape = shape;
            this.check = check;
            this.inputType = inputType;
            this.labels = labels;
            this.values = values;
        }

        static Field line(String key, String label, String hint, String helper,
                          int inputType, Check check) {
            return new Field(key, label, hint, helper, Shape.LINE, check, inputType,
                    null, null);
        }

        static Field paragraph(String key, String label, String hint, String helper,
                               Check check) {
            return new Field(key, label, hint, helper, Shape.PARAGRAPH, check,
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, null, null);
        }

        static Field choice(String key, String label, String helper,
                            String[] labels, String[] values) {
            return new Field(key, label, null, helper, Shape.CHOICE, Check.ANY, 0,
                    labels, values);
        }

        static Field toggle(String key, String label, String helper) {
            return new Field(key, label, null, helper, Shape.SWITCH, Check.ANY, 0,
                    null, null);
        }

        boolean required() {
            return check != Check.ANY;
        }
    }

    /**
     * Whether this field has to be filled in given what else is on the form. An
     * open network has no password, so the password stops being required the
     * moment Open is chosen.
     */
    static boolean requiredNow(Field field, Map<String, String> values) {
        if (field.check == Check.WIFI_KEY) {
            return !SECURITY_OPEN.equals(choice(values, "security", SECURITY_WPA));
        }
        return field.required();
    }

    private static final int TEXT = InputType.TYPE_CLASS_TEXT;
    private static final int URI = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI;
    private static final int EMAIL_TYPE = InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
    private static final int PHONE_TYPE = InputType.TYPE_CLASS_PHONE;
    private static final int SENTENCE = InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    private static final int WORDS = InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_CAP_WORDS;
    private static final int PASSWORD_TYPE = InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;

    static final String SECURITY_WPA = "WPA", SECURITY_WEP = "WEP", SECURITY_OPEN = "nopass";

    /** The questions for one kind of code. */
    static List<Field> fields(Kind kind) {
        List<Field> fields = new ArrayList<>();
        switch (kind) {
            case LINK:
                fields.add(Field.line("url", "Web address", "cmein.com/headshot",
                        "Without https:// it is added for you.", URI, Check.WEB_ADDRESS));
                break;
            case TEXT:
                fields.add(Field.paragraph("text", "Text", "Anything you like",
                        "Scanners show this as it is, so line breaks survive.",
                        Check.REQUIRED));
                break;
            case WIFI:
                fields.add(Field.line("ssid", "Network name (SSID)", "Living room",
                        "Exactly as the router spells it. Capitals matter.",
                        TEXT, Check.SSID));
                fields.add(Field.choice("security", "Security type",
                        "WPA covers WPA, WPA2 and WPA3, which is nearly every router made"
                                + " since 2006. WEP is older gear. Open is a network with no"
                                + " password at all.",
                        new String[]{"WPA / WPA2 / WPA3", "WEP", "Open"},
                        new String[]{SECURITY_WPA, SECURITY_WEP, SECURITY_OPEN}));
                fields.add(Field.line("password", "Password", "The Wi-Fi password",
                        "8 to 63 characters on WPA. Left out when the network is open.",
                        PASSWORD_TYPE, Check.WIFI_KEY));
                fields.add(Field.toggle("hidden", "Hidden network",
                        "Turn this on only if the network does not broadcast its name."));
                break;
            case PHONE:
                fields.add(Field.line("number", "Phone number", "+1 415 555 0123",
                        "Start with + and the country code so it dials from anywhere.",
                        PHONE_TYPE, Check.PHONE_NUMBER));
                break;
            case SMS:
                fields.add(Field.line("number", "Send to", "+1 415 555 0123",
                        "The number the message is addressed to.",
                        PHONE_TYPE, Check.PHONE_NUMBER));
                fields.add(Field.paragraph("body", "Message", "On my way",
                        "Optional. It is filled in for them, not sent on its own.",
                        Check.ANY));
                break;
            case EMAIL:
                fields.add(Field.line("address", "Email address", "name@example.com",
                        null, EMAIL_TYPE, Check.EMAIL_ADDRESS));
                fields.add(Field.line("subject", "Subject", "Optional", null,
                        SENTENCE, Check.ANY));
                fields.add(Field.paragraph("body", "Message", "Optional",
                        "Both are filled into a draft. Nothing is sent by scanning.",
                        Check.ANY));
                break;
            case CONTACT:
                fields.add(Field.line("first", "First name", "Barak", null,
                        WORDS, Check.ANY));
                fields.add(Field.line("last", "Last name", "Burger",
                        "A card needs at least one of the two names.", WORDS, Check.ANY));
                fields.add(Field.line("phone", "Phone", "+1 415 555 0123", null,
                        PHONE_TYPE, Check.ANY));
                fields.add(Field.line("email", "Email", "name@example.com", null,
                        EMAIL_TYPE, Check.ANY));
                fields.add(Field.line("org", "Company", "Optional", null,
                        WORDS, Check.ANY));
                fields.add(Field.line("url", "Website", "Optional",
                        "Saved as a MECARD card, which Android and iOS cameras both"
                                + " offer to add to contacts.", URI, Check.ANY));
                break;
            default:
                throw new IllegalArgumentException("unknown kind " + kind);
        }
        return fields;
    }

    // --- validation -----------------------------------------------------------

    /**
     * The problem with this value, said as a cause and a fix, or null when it is
     * fine. Empty optional fields are fine; empty required ones are not, and are
     * only complained about once the person has left the field.
     */
    static String problem(Kind kind, Field field, Map<String, String> values) {
        String value = text(values, field.key);
        boolean empty = value.isEmpty();

        if (kind == Kind.CONTACT) {
            String contactProblem = contactProblem(field, values, value);
            if (contactProblem != null) {
                return contactProblem;
            }
        }
        if (kind == Kind.WIFI && field.check == Check.WIFI_KEY) {
            return wifiKeyProblem(values, value);
        }
        if (empty) {
            return field.required() ? "Fill in " + field.label.toLowerCase() + "." : null;
        }

        switch (field.check) {
            case WEB_ADDRESS:
                if (value.indexOf(' ') >= 0) {
                    return "A web address cannot contain a space. Remove it, or write it"
                            + " as %20.";
                }
                if (withScheme(value).indexOf('.') < 0 && !value.startsWith("localhost")) {
                    return "That has no domain in it. Add one, like example.com.";
                }
                return null;
            case PHONE_NUMBER:
                if (digitCount(value) < 3) {
                    return "A phone number needs at least 3 digits. Use digits, and + for"
                            + " the country code.";
                }
                if (!value.matches("[0-9+()\\-.,# *]+")) {
                    return "Keep it to digits, spaces and + ( ) - so a phone can dial it.";
                }
                return null;
            case EMAIL_ADDRESS:
                return emailProblem(value);
            case SSID:
                if (utf8Length(value) > 32) {
                    return "A network name is at most 32 characters. Shorten it to match"
                            + " the router.";
                }
                return null;
            default:
                return null;
        }
    }

    private static String contactProblem(Field field, Map<String, String> values,
                                         String value) {
        boolean namesEmpty = text(values, "first").isEmpty() && text(values, "last").isEmpty();
        if (namesEmpty && (field.key.equals("first") || field.key.equals("last"))) {
            return "Put in a first or a last name, so the card has someone on it.";
        }
        if (field.key.equals("email") && !value.isEmpty()) {
            return emailProblem(value);
        }
        if (field.key.equals("phone") && !value.isEmpty() && digitCount(value) < 3) {
            return "A phone number needs at least 3 digits.";
        }
        return null;
    }

    private static String wifiKeyProblem(Map<String, String> values, String value) {
        String security = choice(values, "security", SECURITY_WPA);
        if (SECURITY_OPEN.equals(security)) {
            return null;  // an open network has no password to get wrong
        }
        if (value.isEmpty()) {
            return "Fill in the password, or set the security type to Open.";
        }
        if (SECURITY_WPA.equals(security) && (value.length() < 8 || value.length() > 63)) {
            return "A WPA password is 8 to 63 characters. This one is " + value.length()
                    + ".";
        }
        if (SECURITY_WEP.equals(security) && !isWepKey(value)) {
            return "A WEP key is 5 or 13 characters, or 10 or 26 hex digits.";
        }
        return null;
    }

    private static String emailProblem(String value) {
        int at = value.indexOf('@');
        if (at <= 0 || at != value.lastIndexOf('@') || value.indexOf('.', at) < at + 2
                || value.endsWith(".") || value.indexOf(' ') >= 0) {
            return "An email address needs one @ and a domain, like name@example.com.";
        }
        return null;
    }

    private static boolean isWepKey(String value) {
        if (value.length() == 5 || value.length() == 13) {
            return true;
        }
        return (value.length() == 10 || value.length() == 26)
                && value.matches("[0-9A-Fa-f]+");
    }

    /** True when every field of this kind is good enough to draw a code. */
    static boolean complete(Kind kind, Map<String, String> values) {
        for (Field field : fields(kind)) {
            if (problem(kind, field, values) != null) {
                return false;
            }
        }
        return true;
    }

    // --- building the payload -------------------------------------------------

    /** The exact string that goes inside the QR code. */
    static String build(Kind kind, Map<String, String> values) {
        switch (kind) {
            case LINK:
                return withScheme(text(values, "url"));
            case TEXT:
                return text(values, "text");
            case WIFI:
                return wifi(values);
            case PHONE:
                return "tel:" + compactNumber(text(values, "number"));
            case SMS: {
                String body = text(values, "body");
                String head = "SMSTO:" + compactNumber(text(values, "number"));
                return body.isEmpty() ? head : head + ":" + body;
            }
            case EMAIL:
                return email(values);
            case CONTACT:
                return contact(values);
            default:
                throw new IllegalArgumentException("unknown kind " + kind);
        }
    }

    private static String wifi(Map<String, String> values) {
        String security = choice(values, "security", SECURITY_WPA);
        StringBuilder sb = new StringBuilder("WIFI:");
        sb.append("T:").append(security).append(';');
        sb.append("S:").append(escapeWifi(text(values, "ssid"))).append(';');
        if (!SECURITY_OPEN.equals(security)) {
            sb.append("P:").append(escapeWifi(text(values, "password"))).append(';');
        }
        if ("true".equals(values.get("hidden"))) {
            sb.append("H:true;");
        }
        return sb.append(';').toString();
    }

    private static String email(Map<String, String> values) {
        StringBuilder sb = new StringBuilder("mailto:").append(text(values, "address"));
        String subject = text(values, "subject"), body = text(values, "body");
        String separator = "?";
        if (!subject.isEmpty()) {
            sb.append(separator).append("subject=").append(percentEncode(subject));
            separator = "&";
        }
        if (!body.isEmpty()) {
            sb.append(separator).append("body=").append(percentEncode(body));
        }
        return sb.toString();
    }

    private static String contact(Map<String, String> values) {
        StringBuilder sb = new StringBuilder("MECARD:N:");
        sb.append(escapeMecard(text(values, "last")));
        String first = text(values, "first");
        if (!first.isEmpty()) {
            sb.append(',').append(escapeMecard(first));
        }
        sb.append(';');
        appendMecard(sb, "TEL", compactNumber(text(values, "phone")));
        appendMecard(sb, "EMAIL", text(values, "email"));
        appendMecard(sb, "ORG", text(values, "org"));
        appendMecard(sb, "URL", withScheme(text(values, "url")));
        return sb.append(';').toString();
    }

    private static void appendMecard(StringBuilder sb, String tag, String value) {
        if (!value.isEmpty()) {
            sb.append(tag).append(':').append(escapeMecard(value)).append(';');
        }
    }

    // --- escaping -------------------------------------------------------------

    /**
     * In a WIFI payload a backslash, semicolon, comma, colon and double quote all
     * mean something to the parser, so each is prefixed with a backslash. A
     * password with a semicolon in it fails silently without this.
     */
    private static String escapeWifi(String value) {
        return escape(value, "\\;,:\"");
    }

    /** MECARD reserves the same punctuation it uses as separators. */
    private static String escapeMecard(String value) {
        return escape(value, "\\;:,");
    }

    private static String escape(String value, String reserved) {
        StringBuilder sb = new StringBuilder(value.length() + 4);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (reserved.indexOf(c) >= 0) {
                sb.append('\\');
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /** Percent encoding for the query part of a mailto, done without a library. */
    private static String percentEncode(String value) {
        StringBuilder sb = new StringBuilder();
        byte[] bytes;
        try {
            bytes = value.getBytes("UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 is always available", e);
        }
        for (byte raw : bytes) {
            int b = raw & 0xFF;
            boolean safe = (b >= 'A' && b <= 'Z') || (b >= 'a' && b <= 'z')
                    || (b >= '0' && b <= '9') || b == '-' || b == '_' || b == '.' || b == '~';
            if (safe) {
                sb.append((char) b);
            } else {
                sb.append('%').append(Character.toUpperCase(
                        Character.forDigit(b >> 4, 16))).append(
                        Character.toUpperCase(Character.forDigit(b & 15, 16)));
            }
        }
        return sb.toString();
    }

    // --- small helpers --------------------------------------------------------

    /** Adds https:// when no scheme was typed, which is what people expect. */
    static String withScheme(String url) {
        if (url.isEmpty() || url.matches("(?i)^[a-z][a-z0-9+.\\-]*:.*")) {
            return url;
        }
        return "https://" + url;
    }

    /** Strips the spaces and brackets a person types, which a dialler ignores. */
    private static String compactNumber(String number) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < number.length(); i++) {
            char c = number.charAt(i);
            if (Character.isDigit(c) || c == '+' || c == '#' || c == '*' || c == ',') {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static int digitCount(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            if (Character.isDigit(value.charAt(i))) {
                count++;
            }
        }
        return count;
    }

    private static int utf8Length(String value) {
        try {
            return value.getBytes("UTF-8").length;
        } catch (java.io.UnsupportedEncodingException e) {
            return value.length();
        }
    }

    static String text(Map<String, String> values, String key) {
        String value = values.get(key);
        return value == null ? "" : value.trim();
    }

    static String choice(Map<String, String> values, String key, String fallback) {
        String value = values.get(key);
        return value == null || value.isEmpty() ? fallback : value;
    }

    /** The starting values for a kind, so the choice fields are never unset. */
    static Map<String, String> defaults(Kind kind) {
        Map<String, String> values = new LinkedHashMap<>();
        for (Field field : fields(kind)) {
            if (field.shape == Shape.CHOICE) {
                values.put(field.key, field.values[0]);
            } else if (field.shape == Shape.SWITCH) {
                values.put(field.key, "false");
            } else {
                values.put(field.key, "");
            }
        }
        return values;
    }

    private Payload() {
    }
}
