package org.example.muvimatchr.publicops

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.reactive.function.client.WebClient
import java.nio.file.Files
import java.nio.file.Path

class ImageProxyControllerTest {

    private val upstream = MockWebServer().apply { start() }

    @TempDir
    lateinit var dir: Path

    private fun mvc(maxMb: Long = 500): Pair<MockMvc, ImageCache> {
        val cache = ImageCache(dir.toString(), maxMb, upstream.url("/t/p").toString().removeSuffix("/"), WebClient.builder())
        return MockMvcBuilders.standaloneSetup(ImageProxyController(cache)).build() to cache
    }

    @AfterEach
    fun stop() = upstream.close()

    @Test
    fun `fetches once from TMDB then serves from disk`() {
        upstream.enqueue(MockResponse.Builder().code(200).body("JPEGDATA").build())
        val (mvc) = mvc()
        repeat(2) {
            mvc.get("/img/w500/abcDEF_12-3.jpg").andExpect {
                status { isOk() }
                content { contentType("image/jpeg"); string("JPEGDATA") }
                header { string("Cache-Control", "max-age=2592000, public") }
            }
        }
        assertEquals(1, upstream.requestCount)
        assertEquals("/t/p/w500/abcDEF_12-3.jpg", upstream.takeRequest().url.encodedPath)
    }

    @Test
    fun `rejects unknown sizes and odd file names without calling TMDB`() {
        val (mvc) = mvc()
        mvc.get("/img/original/a.jpg").andExpect { status { isNotFound() } }
        mvc.get("/img/w500/a.exe").andExpect { status { isNotFound() } }
        mvc.get("/img/w500/..%2Fsecret.jpg").andExpect { status { isNotFound() } }
        assertEquals(0, upstream.requestCount)
    }

    @Test
    fun `missing upstream image is a 404`() {
        upstream.enqueue(MockResponse.Builder().code(404).build())
        val (mvc) = mvc()
        mvc.get("/img/w92/missing.png").andExpect { status { isNotFound() } }
    }

    @Test
    fun `trim deletes oldest files above the limit`() {
        val (_, cache) = mvc(maxMb = 1)
        Files.createDirectories(dir.resolve("w500"))
        val old = dir.resolve("w500/old.jpg").also { Files.write(it, ByteArray(700_000)) }
        Files.setLastModifiedTime(old, java.nio.file.attribute.FileTime.fromMillis(1_000))
        val new = dir.resolve("w500/new.jpg").also { Files.write(it, ByteArray(700_000)) }
        cache.trim()
        assertEquals(false, Files.exists(old))
        assertEquals(true, Files.exists(new))
    }

    @Test
    fun `serves the image even when the cache is not writable`() {
        upstream.enqueue(MockResponse.Builder().code(200).body("PNGDATA").build())
        val readOnly = dir.resolve("ro").also { Files.createDirectories(it); it.toFile().setWritable(false) }
        val cache = ImageCache(readOnly.toString(), 500, upstream.url("/t/p").toString().removeSuffix("/"), WebClient.builder())
        val mvc = MockMvcBuilders.standaloneSetup(ImageProxyController(cache)).build()
        mvc.get("/img/w92/logo.png").andExpect {
            status { isOk() }
            content { contentType("image/png"); string("PNGDATA") }
        }
        readOnly.toFile().setWritable(true)
    }

    @Test
    fun `upstream server errors become 502`() {
        upstream.enqueue(MockResponse.Builder().code(500).build())
        val (mvc) = mvc()
        mvc.get("/img/w92/broken.png").andExpect { status { isBadGateway() } }
    }
}
