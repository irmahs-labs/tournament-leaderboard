package dev.irmahs.leaderboard.bugreports;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A bug someone signed in reported from the footer. Deleted with their account. */
@Entity
@Table(name = "bug_reports")
public class BugReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String message;

    /** The address it was sent from, such as /alsace-arena/results. */
    @Column(updatable = false)
    private String page;

    /** The app's version when it was sent. */
    @Column(updatable = false)
    private String version;

    /** The browser's User-Agent. */
    @Column(updatable = false)
    private String browser;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected BugReport() {}

    BugReport(UUID userId, String message, String page, String version, String browser) {
        this.userId = userId;
        this.message = message;
        this.page = page;
        this.version = version;
        this.browser = browser;
    }

    public Long getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getMessage() {
        return message;
    }

    public String getPage() {
        return page;
    }

    public String getVersion() {
        return version;
    }

    public String getBrowser() {
        return browser;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
