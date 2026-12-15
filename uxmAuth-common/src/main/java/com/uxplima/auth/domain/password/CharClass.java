package com.uxplima.auth.domain.password;

public enum CharClass {
    LOWER,
    UPPER,
    DIGIT,
    SYMBOL;

    public boolean matches(int codePoint) {
        return switch (this) {
            case LOWER -> Character.isLowerCase(codePoint);
            case UPPER -> Character.isUpperCase(codePoint);
            case DIGIT -> Character.isDigit(codePoint);
            case SYMBOL -> !Character.isLetterOrDigit(codePoint) && !Character.isWhitespace(codePoint);
        };
    }
}
