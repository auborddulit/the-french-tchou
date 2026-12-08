package io.github.auborddulit.tchou.opendata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Le décodeur protobuf écrit à la main, face à des messages GTFS-RT construits octet par octet. */
class GtfsRealtimeTest {

    private fun varint(v: Long): ByteArray {
        val out = ByteArrayOutputStream()
        var x = v
        while (true) {
            val b = (x and 0x7F).toInt()
            x = x ushr 7
            if (x == 0L) { out.write(b); break }
            out.write(b or 0x80)
        }
        return out.toByteArray()
    }
    private fun num(field: Int, v: Long) = varint((field.toLong() shl 3) or 0) + varint(v)
    private fun bytes(field: Int, b: ByteArray) = varint((field.toLong() shl 3) or 2) + varint(b.size.toLong()) + b
    private fun str(field: Int, s: String) = bytes(field, s.toByteArray())

    private fun event(delay: Long? = null, time: Long? = null) =
        (delay?.let { num(1, it) } ?: ByteArray(0)) + (time?.let { num(2, it) } ?: ByteArray(0))

    private fun entity(tripId: String, date: String, relationship: Long? = null, vararg stops: ByteArray): ByteArray {
        val trip = str(1, tripId) + str(3, date) + (relationship?.let { num(4, it) } ?: ByteArray(0))
        val update = bytes(1, trip) + stops.fold(ByteArray(0)) { acc, s -> acc + bytes(2, s) }
        return bytes(2, str(1, "id-$tripId") + bytes(3, update))
    }

    @Test
    fun retardsEtArretSupprime() {
        val header = bytes(1, str(1, "2.0") + num(3, 1_796_000_000))
        val feed = header + entity(
            "OCESN6201F123", "20261208", null,
            num(1, 3) + bytes(2, event(delay = 300)) + bytes(3, event(delay = 420, time = 1_796_000_600)) + str(4, "StopPoint:OCETGV INOUI-87784009"),
            num(1, 4) + str(4, "StopPoint:OCETGV INOUI-87773002") + num(5, 1),
            // Train en avance : un retard négatif occupe dix octets.
            num(1, 5) + bytes(2, event(delay = -60)) + str(4, "StopPoint:OCETGV INOUI-87751008"),
        )
        val trips = GtfsRealtime.parse(feed)
        assertEquals(1, trips.size)
        val t = trips[0]
        assertEquals("OCESN6201F123", t.tripId)
        assertEquals("20261208", t.startDate)
        assertFalse(t.canceled)
        assertEquals(3, t.stops.size)
        assertEquals(RtStop(3, "StopPoint:OCETGV INOUI-87784009", 300, null, 420, 1_796_000_600, false), t.stops[0])
        assertTrue(t.stops[1].skipped)
        assertNull(t.stops[1].arrivalDelay)
        assertEquals(-60, t.stops[2].arrivalDelay)
    }

    @Test
    fun trainSupprimeEtMemeTrajetSurDeuxJours() {
        val feed = entity("OCESN871234F1", "20261208", 3) + entity("OCESN871234F1", "20261209")
        val trips = GtfsRealtime.parse(feed)
        assertEquals(listOf("20261208", "20261209"), trips.map { it.startDate })
        assertTrue(trips[0].canceled)
        assertFalse(trips[1].canceled)
    }

    @Test
    fun fluxVide() {
        assertEquals(emptyList<RtTrip>(), GtfsRealtime.parse(ByteArray(0)))
    }

    @Test(expected = IOException::class)
    fun fluxTronque() {
        val feed = entity("OCESN6201F123", "20261208")
        GtfsRealtime.parse(feed.copyOf(feed.size - 3))
    }
}
