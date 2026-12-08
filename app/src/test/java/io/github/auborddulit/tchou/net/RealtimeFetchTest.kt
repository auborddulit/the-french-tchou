package io.github.auborddulit.tchou.net

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class RealtimeFetchTest {

    private var now = 1_000_000L
    private var downloads = 0
    private val cache = FeedCache(download = { ++downloads; "flux $downloads" }, clock = { now })

    @Test fun horsLigneRienNestTelecharge() = runBlocking {
        assertNull(cache.get(RtFetch.OFFLINE))
        now += 3_600_000
        assertNull(cache.get(RtFetch.OFFLINE))
        assertEquals(0, downloads)
    }

    @Test fun horsLigneDernierFluxConnu() = runBlocking {
        cache.get(RtFetch.NOW)
        now += 3_600_000
        assertEquals("flux 1", cache.get(RtFetch.OFFLINE))
        assertEquals(1, downloads)
    }

    @Test fun automatiqueToutesLes2Minutes() = runBlocking {
        assertEquals("flux 1", cache.get(RtFetch.AUTO))
        now += 60_000
        assertEquals("flux 1", cache.get(RtFetch.AUTO))
        now += 61_000
        assertEquals("flux 2", cache.get(RtFetch.AUTO))
        assertEquals(1_121_000L, cache.takenAt)
    }

    @Test fun appuiTelechargeUneFois() = runBlocking {
        cache.get(RtFetch.AUTO)
        now += 15_000
        assertEquals("flux 2", cache.get(RtFetch.NOW))
        now += 2_000
        assertEquals("flux 2", cache.get(RtFetch.NOW))   // plusieurs trains actualisés d'un coup
        assertEquals(2, downloads)
    }

    @Test fun volumeCompteCompresse() {
        val content = ByteArray(200_000) { (it % 7).toByte() }
        val zipped = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(content) } }.toByteArray()
        var counted = -1L
        val body = Download.body(ByteArrayInputStream(zipped), "gzip") { counted = it }
        assertArrayEquals(content, body)
        assertEquals(zipped.size.toLong(), counted)

        val plain = Download.body(ByteArrayInputStream(content), null) { counted = it }
        assertArrayEquals(content, plain)
        assertEquals(200_000L, counted)
    }
}
