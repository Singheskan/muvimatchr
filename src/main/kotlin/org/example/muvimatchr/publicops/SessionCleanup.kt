package org.example.muvimatchr.publicops

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Deletes sessions (with their participants and votes) once they are older than
 * sessions.retention-hours. Keeps the database small and is what the privacy policy promises.
 */
@Component
class SessionCleanup(
    private val jdbc: JdbcTemplate,
    @Value("\${sessions.retention-hours:48}") val retentionHours: Long,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.HOURS)
    @Transactional
    fun deleteOldSessions(): Int {
        val cutoff = Timestamp.from(clock.instant().minus(Duration.ofHours(retentionHours)))
        val old = "SELECT id FROM session WHERE created_at < ?"
        jdbc.update("DELETE FROM vote WHERE session_id IN ($old)", cutoff)
        jdbc.update("DELETE FROM participant WHERE session_id IN ($old)", cutoff)
        val sessions = jdbc.update("DELETE FROM session WHERE created_at < ?", cutoff)
        if (sessions > 0) log.info("Deleted {} sessions older than {} h", sessions, retentionHours)
        return sessions
    }
}
