package dev.irmahs.leaderboard.bugreports;

import dev.irmahs.leaderboard.bugreports.BugReportService.Report;
import dev.irmahs.leaderboard.openapi.Refuses;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Sending a bug report from the footer, and the platform admin's Bug reports screen. */
@RestController
@Tag(name = "Bug reports")
public class BugReportController {

    private final BugReportService reports;

    BugReportController(BugReportService reports) {
        this.reports = reports;
    }

    /**
     * Sends a bug report to the platform admin. The browser's User-Agent and the app's version go
     * with it.
     */
    @PostMapping("/api/bug-reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(
            status = 429,
            when = "More than 5 reports from this account in an hour, or too many requests from this address")
    public void send(
            @RequestBody ReportInput input,
            @Parameter(hidden = true) @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String browser,
            @AuthenticationPrincipal OidcUser user) {
        reports.send(user.getSubject(), input.message(), input.page(), browser);
    }

    /** Every bug report, newest first. For platform admins. */
    @GetMapping("/api/platform/bug-reports")
    @Refuses(status = 403, when = "Platform admins only")
    public List<Report> all(@AuthenticationPrincipal OidcUser admin) {
        return reports.all(admin.getSubject());
    }

    /**
     * Deletes a bug report once it's dealt with. For platform admins.
     *
     * @param id the report's id
     */
    @DeleteMapping("/api/platform/bug-reports/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Refuses(status = 403, when = "Platform admins only, or the CSRF token is missing")
    @Refuses(status = 404, when = "No such report")
    public void delete(@PathVariable long id, @AuthenticationPrincipal OidcUser admin) {
        reports.delete(admin.getSubject(), id);
    }

    /**
     * @param message what went wrong, 2,000 characters at most
     * @param page the address it was sent from, on this site; anything else is left out
     */
    public record ReportInput(String message, String page) {}
}
