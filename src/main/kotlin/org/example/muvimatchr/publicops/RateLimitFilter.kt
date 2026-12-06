package org.example.muvimatchr.publicops

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * There are no accounts, so anyone could create sessions in a loop and burn through the TMDB
 * quota and the database. Fixed one-hour windows per client address (and one global cap for
 * new sessions) keep that in check without bothering normal groups.
 *
 * The client address comes from request.remoteAddr; with server.forward-headers-strategy=native
 * Tomcat takes it from X-Forwarded-For when the request arrives from a private-network proxy
 * (Caddy or the Tailscale container).
 */
@Component
class RateLimitFilter(
    @Value("\${ratelimit.sessions-per-hour:20}") private val sessionsPerHour: Int,
    @Value("\${ratelimit.joins-per-hour:60}") private val joinsPerHour: Int,
    @Value("\${ratelimit.sessions-per-hour-total:300}") private val sessionsTotalPerHour: Int,
    private val clock: Clock = Clock.systemUTC(),
) : OncePerRequestFilter() {

    private class Window(val hour: Long) {
        val counts = ConcurrentHashMap<String, AtomicInteger>()
    }

    @Volatile
    private var window = Window(currentHour())

    private fun currentHour() = clock.millis() / 3_600_000

    private fun windowNow(): Window {
        val h = currentHour()
        var w = window
        if (w.hour != h) synchronized(this) {
            w = window
            if (w.hour != h) { w = Window(h); window = w }
        }
        return w
    }

    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        request.method != "POST" || kindOf(request.requestURI) == null

    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val kind = kindOf(request.requestURI)!!
        val w = windowNow()
        val ip = request.remoteAddr ?: "unknown"
        val over = when (kind) {
            Kind.CREATE ->
                w.counts.computeIfAbsent("c:$ip") { AtomicInteger() }.incrementAndGet() > sessionsPerHour ||
                    w.counts.computeIfAbsent("c:*") { AtomicInteger() }.incrementAndGet() > sessionsTotalPerHour
            Kind.JOIN ->
                w.counts.computeIfAbsent("j:$ip") { AtomicInteger() }.incrementAndGet() > joinsPerHour
        }
        if (over) {
            response.status = 429
            response.setHeader("Retry-After", "3600")
            response.contentType = "text/plain;charset=UTF-8"
            response.writer.write("Too many requests from your network. Please try again in an hour.")
            return
        }
        chain.doFilter(request, response)
    }

    private enum class Kind { CREATE, JOIN }

    private fun kindOf(uri: String): Kind? = when {
        uri == "/api/sessions" || uri == "/api/sessions/" -> Kind.CREATE
        JOIN_PATTERN.matches(uri) -> Kind.JOIN
        else -> null
    }

    private companion object {
        val JOIN_PATTERN = Regex("^/api/sessions/[^/]+/participants/?$")
    }
}
