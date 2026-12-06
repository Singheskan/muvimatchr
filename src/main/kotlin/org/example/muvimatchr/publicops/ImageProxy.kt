package org.example.muvimatchr.publicops

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.io.ByteArrayResource
import org.springframework.core.io.FileSystemResource
import org.springframework.core.io.Resource
import org.springframework.http.HttpStatus
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientException
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.netty.http.client.HttpClient
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.io.path.fileSize
import kotlin.io.path.getLastModifiedTime

/**
 * Serves TMDB posters and provider logos from our own origin, so visitors' browsers never
 * contact image.tmdb.org (their IP addresses stay with us). Images are cached on disk.
 */
@Component
class ImageCache(
    @Value("\${images.cache-dir:\${java.io.tmpdir}/muvimatchr-images}") cacheDir: String,
    @Value("\${images.cache-max-mb:500}") private val maxMb: Long,
    @Value("\${images.upstream-base-url:https://image.tmdb.org/t/p}") upstreamBaseUrl: String,
    builder: WebClient.Builder,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val root: Path = Path.of(cacheDir).also {
        runCatching { Files.createDirectories(it) }.onFailure { e -> log.warn("Image cache dir unusable: {}", e.toString()) }
    }

    private val client: WebClient = builder.clone()
        .baseUrl(upstreamBaseUrl)
        .clientConnector(ReactorClientHttpConnector(HttpClient.create().responseTimeout(Duration.ofSeconds(10))))
        .codecs { it.defaultCodecs().maxInMemorySize(5 * 1024 * 1024) }
        .build()

    sealed interface Result {
        data class Cached(val path: Path) : Result
        data class Fresh(val bytes: ByteArray) : Result
    }

    /**
     * Returns the image from disk, downloading it first if needed; null if TMDB has no such
     * image. If the cache cannot be written, the downloaded bytes are served anyway.
     */
    fun get(size: String, file: String): Result? {
        val target = root.resolve(size).resolve(file)
        if (Files.exists(target)) return Result.Cached(target)
        val bytes = try {
            client.get().uri("/{size}/{file}", size, file).retrieve().bodyToMono(ByteArray::class.java).block()
        } catch (e: WebClientResponseException.NotFound) {
            null
        } ?: return null
        return try {
            Files.createDirectories(target.parent)
            val tmp = Files.createTempFile(target.parent, ".dl", ".tmp")
            Files.write(tmp, bytes)
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            Result.Cached(target)
        } catch (e: java.io.IOException) {
            log.warn("Could not cache image {}/{}: {}", size, file, e.toString())
            Result.Fresh(bytes)
        }
    }

    /** Keeps the cache below its size limit by deleting the least recently written files. */
    @Scheduled(fixedDelay = 6, initialDelay = 1, timeUnit = TimeUnit.HOURS)
    fun trim() {
        if (!Files.isDirectory(root)) return
        val limit = maxMb * 1024 * 1024
        val files = Files.walk(root).use { s -> s.filter { Files.isRegularFile(it) }.toList() }
        var total = files.sumOf { it.fileSize() }
        if (total <= limit) return
        for (f in files.sortedBy { it.getLastModifiedTime() }) {
            if (total <= limit * 8 / 10) break
            total -= f.fileSize()
            Files.deleteIfExists(f)
        }
    }
}

@RestController
class ImageProxyController(private val cache: ImageCache) {

    @GetMapping("/img/{size}/{file}")
    fun image(@PathVariable size: String, @PathVariable file: String): ResponseEntity<Resource> {
        if (size !in ALLOWED_SIZES || !FILE_PATTERN.matches(file)) return ResponseEntity.notFound().build()
        val result = try {
            cache.get(size, file)
        } catch (e: WebClientException) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build()
        } ?: return ResponseEntity.notFound().build()
        val body: Resource = when (result) {
            is ImageCache.Result.Cached -> FileSystemResource(result.path)
            is ImageCache.Result.Fresh -> ByteArrayResource(result.bytes)
        }
        val type = when (file.substringAfterLast('.')) {
            "png" -> MediaType.IMAGE_PNG
            "svg" -> MediaType.parseMediaType("image/svg+xml")
            else -> MediaType.IMAGE_JPEG
        }
        return ResponseEntity.ok()
            .contentType(type)
            .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
            .body(body)
    }

    companion object {
        val ALLOWED_SIZES = setOf("w92", "w154", "w185", "w342", "w500")
        val FILE_PATTERN = Regex("^[A-Za-z0-9_-]{1,64}\\.(jpg|png|svg)$")
    }
}
