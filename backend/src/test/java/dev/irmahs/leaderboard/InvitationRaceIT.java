package dev.irmahs.leaderboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.irmahs.leaderboard.accounts.AccountService;
import dev.irmahs.leaderboard.accounts.GoogleProfile;
import dev.irmahs.leaderboard.accounts.InvitationService;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The same invitation accepted twice at once, such as by a double click: needs real transactions. */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class InvitationRaceIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    InvitationService invitations;

    @Autowired
    AccountService accounts;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransactionTemplate transaction;

    @Test
    void theSecondFindsTheInvitationUsedUp() {
        accounts.signIn(new GoogleProfile("google-newcomer", "newcomer@example.com", "Newcomer"));
        UUID wren = jdbc.sql("""
                        WITH arena AS (
                          INSERT INTO organizations (slug, name) VALUES ('race-arena', 'Race Arena') RETURNING id)
                        INSERT INTO players (organization_id, riot_id, expected_email)
                        SELECT id, 'Wren#EUW', 'newcomer@example.com' FROM arena RETURNING id""").query(UUID.class).single();

        CompletableFuture<Void> second = transaction.execute(status -> {
            invitations.accept("google-newcomer", wren);
            CompletableFuture<Void> started =
                    CompletableFuture.runAsync(() -> invitations.accept("google-newcomer", wren));
            waitUntilBlocked();
            return started;
        });

        assertThatThrownBy(second::join)
                .isInstanceOf(CompletionException.class)
                .cause()
                .isInstanceOfSatisfying(
                        ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThat(jdbc.sql("SELECT count(*) FROM organization_members WHERE player_id = :wren")
                        .param("wren", wren)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    /** Gives the second request time to wait for the first one's lock, 5 seconds at most. */
    private void waitUntilBlocked() {
        for (int i = 0; i < 50; i++) {
            Boolean blocked = jdbc.sql("SELECT EXISTS (SELECT 1 FROM pg_locks WHERE NOT granted)")
                    .query(Boolean.class)
                    .single();
            if (blocked) {
                return;
            }
            jdbc.sql("SELECT 1 FROM pg_sleep(0.1)").query(Integer.class).single();
        }
    }
}
