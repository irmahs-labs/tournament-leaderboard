package dev.irmahs.leaderboard.members;

/** Whether what an admin typed can be the email of a Google account. */
public final class EmailAddress {

    private static final int MAX_LENGTH = 254;

    private EmailAddress() {}

    /** One @, no spaces, and a dot inside the part after the @: enough to catch a typo. */
    public static boolean looksRight(String text) {
        int at = text.indexOf('@');
        String domain = text.substring(at + 1);
        return at > 0
                && at == text.lastIndexOf('@')
                && domain.indexOf('.') > 0
                && !domain.endsWith(".")
                && text.length() <= MAX_LENGTH
                && text.chars().noneMatch(Character::isWhitespace);
    }
}
