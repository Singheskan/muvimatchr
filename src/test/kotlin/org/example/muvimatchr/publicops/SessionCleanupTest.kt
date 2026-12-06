package org.example.muvimatchr.publicops

import org.example.muvimatchr.session.Participant
import org.example.muvimatchr.session.ParticipantRepository
import org.example.muvimatchr.session.Session
import org.example.muvimatchr.session.SessionRepository
import org.example.muvimatchr.support.PostgresTestSupport
import org.example.muvimatchr.voting.Vote
import org.example.muvimatchr.voting.VoteChoice
import org.example.muvimatchr.voting.VoteRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Duration
import java.time.Instant

class SessionCleanupTest : PostgresTestSupport() {

    @Autowired lateinit var cleanup: SessionCleanup
    @Autowired lateinit var sessions: SessionRepository
    @Autowired lateinit var participants: ParticipantRepository
    @Autowired lateinit var votes: VoteRepository

    private fun sessionWithVote(code: String, age: Duration): Session {
        val s = sessions.save(Session(joinCode = code, createdAt = Instant.now().minus(age)))
        val p = participants.save(Participant(session = s, displayName = "Ann", tokenHash = code.padEnd(64, '0')))
        votes.save(Vote(session = s, participant = p, movieId = 550, choice = VoteChoice.LIKE))
        return s
    }

    @Test
    fun `deletes sessions past the retention time with their participants and votes`() {
        val old = sessionWithVote("OLD001", Duration.ofHours(cleanup.retentionHours + 1))
        val fresh = sessionWithVote("NEW001", Duration.ofHours(1))

        assertTrue(cleanup.deleteOldSessions() >= 1)

        assertEquals(false, sessions.existsById(old.id!!))
        assertEquals(true, sessions.existsById(fresh.id!!))
        assertEquals(0, votes.findAll().count { it.session.id == old.id })
        assertEquals(1, votes.findAll().count { it.session.id == fresh.id })
    }
}
