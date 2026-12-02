package dev.irmahs.leaderboard.bugreports;

import dev.irmahs.leaderboard.bugreports.BugReportService.Report;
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
public class BugReportController {

    private final BugReportService reports;

    BugReportController(BugReportService reports) {
        this.reports = reports;
    }

    @PostMapping("/api/bug-reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void send(
            @RequestBody ReportInput input,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String browser,
            @AuthenticationPrincipal OidcUser user) {
        reports.send(user.getSubject(), input.message(), input.page(), browser);
    }

    @GetMapping("/api/platform/bug-reports")
    public List<Report> all(@AuthenticationPrincipal OidcUser admin) {
        return reports.all(admin.getSubject());
    }

    @DeleteMapping("/api/platform/bug-reports/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id, @AuthenticationPrincipal OidcUser admin) {
        reports.delete(admin.getSubject(), id);
    }

    /**
     * @param message what went wrong
     * @param page the address it was sent from
     */
    public record ReportInput(String message, String page) {}
}
