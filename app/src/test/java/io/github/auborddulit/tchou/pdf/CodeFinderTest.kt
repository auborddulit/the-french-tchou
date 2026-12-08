package io.github.auborddulit.tchou.pdf

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.aztec.AztecWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** La recherche du code, sur des pages et des images fabriquées pour l'occasion. */
class CodeFinderTest {

    /** Long contenu, comme un billet signé : donne un QR code dense (près de 100 modules de côté). */
    private val dense = (1..45).joinToString("") { "Ouigo%02d-x7k2q9zp4;".format(it) }

    private fun qr(text: String): BitMatrix =
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))

    /** Une page A4 blanche, avec du « texte » (petits traits) et un code dessiné en vectoriel. */
    private class FakePage(val code: BitMatrix, val codeX: Float, val codeY: Float, val codeSize: Float) : PageRaster {
        override val width = 595f
        override val height = 842f
        var fineRenders = 0

        private fun dark(x: Float, y: Float): Boolean {
            // Le code
            val mx = ((x - codeX) / codeSize * code.width)
            val my = ((y - codeY) / codeSize * code.height)
            if (mx >= 0 && my >= 0 && mx < code.width && my < code.height) return code.get(mx.toInt(), my.toInt())
            // Des lignes de texte : traits de 5 points de haut, de longueurs variables, hors de la zone du code.
            val line = (y / 14f).toInt()
            if (y - line * 14f > 5f || x < 40f || x > 380f || y < 60f) return false
            val word = (x / 9f).toInt()
            return Random((line * 1000 + word).toLong()).nextInt(4) != 0 && x - word * 9f < 6f
        }

        override fun render(x0: Float, y0: Float, w: Float, h: Float, scale: Float): LuminanceSource {
            if (scale > 3f) fineRenders++
            val pw = (w * scale).toInt()
            val ph = (h * scale).toInt()
            val px = IntArray(pw * ph)
            for (py in 0 until ph) for (qx in 0 until pw) {
                px[py * pw + qx] = if (dark(x0 + (qx + 0.5f) / scale, y0 + (py + 0.5f) / scale)) 0xFF000000.toInt() else -1
            }
            return RGBLuminanceSource(pw, ph, px)
        }
    }

    @Test
    fun qrDenseTropPetitPourLePremierPassage() {
        // 3 cm de côté : environ 2 pixels par module à 180 dpi.
        val page = FakePage(qr(dense), 440f, 90f, 85f)
        assertTrue("modules : ${page.code.width}", page.code.width > 90)
        assertNull(CodeFinder.find(page, fine = false))
        val found = CodeFinder.find(page, fine = true)
        assertNotNull(found)
        assertEquals(dense, found!!.text)
        assertEquals(BarcodeFormat.QR_CODE, found.format)
        // Le rectangle à découper contient tout le code.
        assertTrue(found.x0 <= 440f && found.y0 <= 90f && found.x1 >= 525f && found.y1 >= 175f)
        assertTrue(found.x1 - found.x0 < 140f)
    }

    @Test
    fun qrSimpleTrouveDesLePremierPassage() {
        val page = FakePage(qr("4X7K2Q-DUPONT-6201"), 420f, 600f, 110f)
        val found = CodeFinder.find(page, fine = true)
        assertEquals("4X7K2Q-DUPONT-6201", found?.text)
        assertEquals(0, page.fineRenders)
    }

    @Test
    fun qrQuiNEstQuUnLienIgnore() {
        val page = FakePage(qr("https://www.ter.sncf.com/occitanie"), 420f, 600f, 110f)
        assertNull(CodeFinder.find(page, fine = true))
    }

    @Test
    fun aztecTrouve() {
        val aztec = AztecWriter().encode("i0CVN4X7K2Q0000000000DUPONT", BarcodeFormat.AZTEC, 0, 0)
        val found = CodeFinder.find(FakePage(aztec, 400f, 300f, 120f), fine = false)
        assertEquals("i0CVN4X7K2Q0000000000DUPONT", found?.text)
        assertEquals(BarcodeFormat.AZTEC, found?.format)
    }

    @Test
    fun pageSansCode() {
        val vide = BitMatrix(1)
        assertNull(CodeFinder.find(FakePage(vide, 400f, 300f, 0.5f), fine = true))
    }

    @Test
    fun imageIntegreeAUnPixelParModule() {
        val m = qr(dense)
        val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) 0xFF000000.toInt() else -1 }
        val r = CodeFinder.decodeImage(px, m.width, m.height, wantQr = true)
        assertEquals(dense, r?.text)
        assertNull(CodeFinder.decodeImage(px, m.width, m.height, wantQr = false))
    }

    @Test
    fun arretSurDemande() {
        val page = FakePage(qr(dense), 440f, 90f, 85f)
        var calls = 0
        try {
            CodeFinder.find(page, fine = true) { if (++calls > 3) throw IllegalStateException("annulé") }
            throw AssertionError("la recherche aurait dû s'arrêter")
        } catch (e: IllegalStateException) {
            assertEquals("annulé", e.message)
        }
    }
}
