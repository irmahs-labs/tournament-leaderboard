package dev.irmahs.leaderboard.bugreports;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface BugReportRepository extends JpaRepository<BugReport, Long> {

    List<BugReport> findAllByOrderByCreatedAtDesc();
}
