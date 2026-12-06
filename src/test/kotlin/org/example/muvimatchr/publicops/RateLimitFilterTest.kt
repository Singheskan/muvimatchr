package org.example.muvimatchr.publicops

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class RateLimitFilterTest {

    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    }

    private val clock = MutableClock(Instant.parse("2026-12-05T20:00:00Z"))
    private val filter = RateLimitFilter(sessionsPerHour = 2, joinsPerHour = 3, sessionsTotalPerHour = 5, clock = clock)

    private fun post(uri: String, ip: String = "203.0.113.7"): Int {
        val req = MockHttpServletRequest("POST", uri).apply { remoteAddr = ip }
        val res = MockHttpServletResponse()
        filter.doFilter(req, res, MockFilterChain())
        return res.status
    }

    @Test
    fun `limits session creation per address and resets next hour`() {
        assertEquals(200, post("/api/sessions"))
        assertEquals(200, post("/api/sessions"))
        assertEquals(429, post("/api/sessions"))
        assertEquals(200, post("/api/sessions", ip = "198.51.100.1"))
        clock.now = clock.now.plusSeconds(3600)
        assertEquals(200, post("/api/sessions"))
    }

    @Test
    fun `global cap applies across addresses`() {
        repeat(5) { assertEquals(200, post("/api/sessions", ip = "198.51.100.$it")) }
        assertEquals(429, post("/api/sessions", ip = "198.51.100.99"))
    }

    @Test
    fun `limits joins separately and ignores other requests`() {
        repeat(3) { assertEquals(200, post("/api/sessions/ABC123/participants")) }
        assertEquals(429, post("/api/sessions/ABC123/participants"))
        assertEquals(200, post("/api/sessions")) // own budget
        repeat(10) { assertEquals(200, post("/api/sessions/0d6c/votes")) }
        val get = MockHttpServletResponse()
        filter.doFilter(MockHttpServletRequest("GET", "/api/sessions"), get, MockFilterChain())
        assertEquals(200, get.status)
    }
}
