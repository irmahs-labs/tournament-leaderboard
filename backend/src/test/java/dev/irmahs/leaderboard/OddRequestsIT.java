package dev.irmahs.leaderboard;

import static dev.irmahs.leaderboard.AdminTestSupport.ADMIN;
import static dev.irmahs.leaderboard.AdminTestSupport.call;
import static org.assertj.core.api.Assertions.assertThat;

import dev.irmahs.leaderboard.accounts.AccountService;
import dev.irmahs.leaderboard.organizations.Organization;
import jakarta.persistence.EntityManager;
import java.net.URI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Values no form sends, which each used to answer 500. Each test rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class OddRequestsIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    static final String API = "/api/orgs/alsace-arena/admin";
    static final String GAME = "/seasons/1/matches/1/games/1";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    EntityManager em;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    AccountService accounts;

    @BeforeEach
    void seed() {
        Organization alsace = new Organization("alsace-arena", "Alsace Arena", "Spike Tournament");
        Organization lyon = new Organization("lyon-game-bar", "Lyon Game Bar", null);
        em.persist(alsace);
        em.persist(lyon);
        em.flush();
        AdminTestSupport.signInEveryone(accounts, em, jdbc, alsace, lyon);
        assertThat(call(
                        mvc,
                        HttpMethod.POST,
                        API + "/seasons",
                        "{\"name\": \"Season 1\", \"matchCount\": 8, \"minGames\": 1, \"maxGames\": 2}",
                        ADMIN))
                .hasStatus(201);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
                    PUT  | /seasons/1/matches/1/games/1 | {"lines": [null]}
                    PUT  | /seasons/1/matches/1/games/1 | {"lines": [{"riotId": "Kes#EUW", "stats": {}, "manualBonuses": [null]}]}
                    PUT  | /seasons/1/matches/1/games/1 | {"matchDate": "+999999999-12-31", "lines": []}
                    PUT  | /seasons/1/matches/1/games/1 | {"matchDate": "-0001-01-01", "lines": []}
                    POST | /seasons/1/bonus-check       | [null]
                    POST | /seasons                     | {"name": "Season\\u0000 2", "matchCount": 8, "minGames": 1, "maxGames": 2}
                    """)
    void isRefusedInARequestsJson(String method, String address, String body) {
        assertThat(call(mvc, HttpMethod.valueOf(method), API + address, body, ADMIN))
                .hasStatus(400);
    }

    @Test
    void aZeroCharacterIsRefusedInAnAddressToo() {
        assertThat(mvc.get().uri(URI.create(API + "/players?q=a%00b")).with(ADMIN))
                .hasStatus(400);
    }

    @Test
    void aStatSentAsNullIsStillOneLeftEmpty() {
        assertThat(call(
                        mvc,
                        HttpMethod.PUT,
                        API + GAME,
                        "{\"lines\": [{\"riotId\": \"Kes#EUW\", \"stats\": {\"KILLS\": null, \"DEATHS\": 2}}]}",
                        ADMIN))
                .hasStatusOk();
    }
}
