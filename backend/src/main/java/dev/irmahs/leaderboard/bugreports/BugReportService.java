package dev.irmahs.leaderboard.bugreports;

import dev.irmahs.leaderboard.accounts.AccountService;
import dev.irmahs.leaderboard.accounts.AppUser;
import dev.irmahs.leaderboard.security.RateLimit;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Bug reports: anyone signed in sends one from the footer, the platform admin reads them and
 * deletes each once it's dealt with.
 */
@Service
@Transactional
public class BugReportService {

    static final int MAX_MESSAGE = 2000;
    static final int MAX_PAGE = 300;
    static final int MAX_BROWSER = 300;

    /**
     * An address on this site: one slash, then no second one, backslash, space or invisible
     * character, all of which a browser can read as the start of another site's address.
     */
    private static final Pattern PAGE = Pattern.compile("/(?!/)[^\\\\\\s\\p{Cntrl}]*");

    /** Reports one person may send per hour: enough for a bad evening, not enough to flood. */
    static final int PER_HOUR = 5;

    private final BugReportRepository reports;
    private final AccountService accounts;
    private final String version;
    private final RateLimit limit = new RateLimit(PER_HOUR, Duration.ofHours(1));

    BugReportService(BugReportRepository reports, AccountService accounts, Optional<BuildProperties> build) {
        this.reports = reports;
        this.accounts = accounts;
        this.version = build.map(BuildProperties::getVersion).orElse(null);
    }

    /**
     * Saves a report from the signed-in person.
     *
     * @param page the address it was sent from, cut to {@value #MAX_PAGE} characters; left out when
     *     it isn't on this site, since the platform admin opens it from the report
     * @param browser the browser's User-Agent; cut to {@value #MAX_BROWSER} characters
     * @throws ResponseStatusException 400 for an empty message or one over {@value #MAX_MESSAGE}
     *     characters, 401 without an account, 429 beyond {@value #PER_HOUR} an hour
     */
    public void send(String googleSub, String message, String page, String browser) {
        AppUser user = accounts.requireUser(googleSub);
        String text = message == null ? "" : message.strip();
        if (text.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Say what went wrong");
        }
        if (text.length() > MAX_MESSAGE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keep it under " + MAX_MESSAGE + " characters");
        }
        if (!limit.allow(user.getId().toString())) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS, "That's " + PER_HOUR + " reports this hour: try again later");
        }
        reports.save(new BugReport(user.getId(), text, pageOf(page), version, cut(browser, MAX_BROWSER)));
    }

    /**
     * Every report, newest first, with who sent it.
     *
     * @throws ResponseStatusException 403 for anyone but a platform admin
     */
    @Transactional(readOnly = true)
    public List<Report> all(String googleSub) {
        accounts.requirePlatformAdmin(googleSub);
        List<BugReport> all = reports.findAllByOrderByCreatedAtDesc();
        Map<UUID, AppUser> users =
                accounts.usersById(all.stream().map(BugReport::getUserId).toList());
        return all.stream()
                .map(report -> {
                    AppUser user = users.get(report.getUserId());
                    return new Report(
                            report.getId(),
                            report.getMessage(),
                            report.getPage(),
                            report.getVersion(),
                            report.getBrowser(),
                            report.getCreatedAt(),
                            user == null ? null : user.getEmail(),
                            user == null ? null : user.getDisplayName());
                })
                .toList();
    }

    /**
     * Deletes a report once it's dealt with.
     *
     * @throws ResponseStatusException 403 for anyone but a platform admin, 404 for an unknown one
     */
    public void delete(String googleSub, long id) {
        accounts.requirePlatformAdmin(googleSub);
        BugReport report = reports.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such report"));
        reports.delete(report);
    }

    private static String pageOf(String value) {
        String page = cut(value, MAX_PAGE);
        return page != null && PAGE.matcher(page).matches() ? page : null;
    }

    private static String cut(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        return stripped.length() > max ? stripped.substring(0, max) : stripped;
    }

    /**
     * One report on the platform admin's screen.
     *
     * @param email who sent it
     * @param name their name on Google
     */
    public record Report(
            long id,
            String message,
            String page,
            String version,
            String browser,
            Instant createdAt,
            String email,
            String name) {}
}
