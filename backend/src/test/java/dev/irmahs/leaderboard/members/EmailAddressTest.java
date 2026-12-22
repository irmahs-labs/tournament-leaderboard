package dev.irmahs.leaderboard.members;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EmailAddressTest {

    @ParameterizedTest
    @ValueSource(strings = {"swift@example.com", "a.b+c@mail.example.fr", "x@y.z"})
    void anEmailLooksRight(String text) {
        assertThat(EmailAddress.looksRight(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "not an email",
                "@example.com",
                "quentin@",
                "a@@example.com",
                "a@b@example.com",
                "a@example",
                "a@.com",
                "a@example.",
                "quen tin@example.com"
            })
    void anythingElseDoesNot(String text) {
        assertThat(EmailAddress.looksRight(text)).isFalse();
    }

    @Test
    void anEmailHasAtMost254Characters() {
        String domain = "@example.com";
        assertThat(EmailAddress.looksRight("a".repeat(254 - domain.length()) + domain))
                .isTrue();
        assertThat(EmailAddress.looksRight("a".repeat(255 - domain.length()) + domain))
                .isFalse();
    }
}
