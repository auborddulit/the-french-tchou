package io.github.auborddulit.tchou.pdf

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Reader
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.aztec.AztecReader
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.datamatrix.DataMatrixReader
import com.google.zxing.pdf417.PDF417Reader
import com.google.zxing.qrcode.QRCodeReader
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Une page de PDF qu'on peut dessiner, en entier ou en partie, à l'échelle voulue. Dimensions en points PDF. */
interface PageRaster {
    val width: Float
    val height: Float
    /** La zone ([x0], [y0], [w], [h]) de la page, dessinée à [scale] pixels par point. */
    fun render(x0: Float, y0: Float, w: Float, h: Float, scale: Float): LuminanceSource
}

/** Un code trouvé dans une page : son contenu et le rectangle (en points, marge comprise) à découper. */
data class FoundCode(val text: String, val format: BarcodeFormat, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

/**
 * Recherche du code d'un billet (Aztec, PDF417, DataMatrix, QR) dans une image ou une page.
 * Sans dépendance à Android, pour pouvoir être testée.
 */
object CodeFinder {

    private const val SCAN_SCALE = 2.5f               // ≈ 180 dpi : premier passage sur la page entière
    private const val MAX_SCAN_PIXELS = 12_000_000f   // ≈ 48 Mo d'image : au-delà, on réduit l'échelle
    private const val FINE_SCALE = 5f                 // ≈ 360 dpi : second passage, par morceaux
    private const val TILE_PT = 300f                  // côté d'un morceau, en points
    private const val TILE_STEP_PT = 150f             // recouvrement : un code de 5 cm tient toujours dans un morceau
    private const val MIN_IMAGE_SIDE = 400            // une image de code plus petite est agrandie avant lecture

    private val HINTS = mapOf(DecodeHintType.TRY_HARDER to true)

    /** Formats de billets, du plus probable au moins probable. Le QR code passe en dernier :
     *  sur certains billets TER, c'est un simple lien vers un site, pas le titre de transport. */
    private val TICKET_READERS: List<Reader> = listOf(AztecReader(), PDF417Reader(), DataMatrixReader())
    private val QR_READER: List<Reader> = listOf(QRCodeReader())

    private fun isTicketQr(r: Result) =
        r.barcodeFormat == BarcodeFormat.QR_CODE && !r.text.orEmpty().trim().startsWith("http", ignoreCase = true)

    private fun tryReaders(source: LuminanceSource, readers: List<Reader>): Result? {
        // GlobalHistogram d'abord : c'est lui qui lit le mieux les codes Aztec rendus depuis un PDF.
        for (binarizer in listOf(GlobalHistogramBinarizer(source), HybridBinarizer(source))) {
            val bitmap = BinaryBitmap(binarizer)
            for (reader in readers) {
                try {
                    return reader.decode(bitmap, HINTS)
                } catch (_: ReaderException) {
                } catch (_: IllegalArgumentException) {
                } catch (_: ArrayIndexOutOfBoundsException) {
                } finally {
                    reader.reset()
                }
            }
        }
        return null
    }

    private fun ticketQr(source: LuminanceSource): Result? = tryReaders(source, QR_READER)?.takeIf { isTicketQr(it) }

    // ------------------------------------------------------------------ image intégrée au PDF

    /**
     * Lit le code d'une image (pixels ARGB sur fond blanc). [wantQr] : seulement un QR code de billet,
     * sinon seulement les autres formats.
     * Une image de code est souvent enregistrée à 1 ou 2 pixels par module et sans marge, ce que le
     * lecteur ne sait pas lire : on l'agrandit sans la flouter et on l'entoure de blanc.
     */
    fun decodeImage(pixels: IntArray, width: Int, height: Int, wantQr: Boolean): Result? {
        val source = enlarge(pixels, width, height)
        return if (wantQr) ticketQr(source) else tryReaders(source, TICKET_READERS)
    }

    internal fun enlarge(pixels: IntArray, width: Int, height: Int): RGBLuminanceSource {
        val factor = max(1, ceil(MIN_IMAGE_SIDE / min(width, height).toFloat()).toInt())
        val margin = max(8, max(width, height) * factor / 10)
        val w = width * factor + 2 * margin
        val h = height * factor + 2 * margin
        val out = IntArray(w * h) { -1 }   // blanc
        for (y in 0 until height) {
            val row = (y * factor + margin) * w + margin
            for (x in 0 until width) {
                val p = pixels[y * width + x]
                for (dx in 0 until factor) out[row + x * factor + dx] = p
            }
            for (dy in 1 until factor) System.arraycopy(out, row, out, row + dy * w, width * factor)
        }
        return RGBLuminanceSource(w, h, out)
    }

    // ------------------------------------------------------------------ code dessiné dans la page

    /**
     * Cherche le code dans la page. Premier passage sur la page entière ; si rien n'est trouvé et que
     * [fine] est vrai, second passage par morceaux à haute définition : un QR code dense (billets OUIGO)
     * n'a que 2 pixels par module au premier passage, trop peu pour être lu.
     * [check] est appelé régulièrement et peut lever une exception pour tout arrêter (import annulé).
     */
    fun find(page: PageRaster, fine: Boolean, check: () -> Unit = {}): FoundCode? {
        val scale = min(SCAN_SCALE, sqrt(MAX_SCAN_PIXELS / (page.width * page.height)))
        val whole = page.render(0f, 0f, page.width, page.height, scale)
        val found = slidingSearch(whole, check)
            ?: tryReaders(whole, TICKET_READERS)?.let { it to (0 to 0) }
            ?: ticketQr(whole)?.let { it to (0 to 0) }
        if (found != null) return box(page, found.first, found.second.first / scale, found.second.second / scale, scale)
        if (!fine) return null

        var y = 0f
        while (true) {
            var x = 0f
            while (true) {
                check()
                val w = min(TILE_PT, page.width - x)
                val h = min(TILE_PT, page.height - y)
                if (w > 20f && h > 20f) {
                    val tile = page.render(x, y, w, h, FINE_SCALE)
                    val r = tryReaders(tile, TICKET_READERS) ?: ticketQr(tile)
                    if (r != null) box(page, r, x, y, FINE_SCALE)?.let { return it }
                }
                if (x + TILE_PT >= page.width) break
                x += TILE_STEP_PT
            }
            if (y + TILE_PT >= page.height) break
            y += TILE_STEP_PT
        }
        return null
    }

    /** Rectangle du code dans la page, à partir des repères du lecteur (pixels d'une zone placée en [originX], [originY]). */
    private fun box(page: PageRaster, result: Result, originX: Float, originY: Float, scale: Float): FoundCode? {
        val pts = result.resultPoints?.filterNotNull().orEmpty()
        if (pts.isEmpty()) return null
        var minX = pts.minOf { it.x } / scale + originX; var maxX = pts.maxOf { it.x } / scale + originX
        var minY = pts.minOf { it.y } / scale + originY; var maxY = pts.maxOf { it.y } / scale + originY
        val size = max(maxX - minX, maxY - minY)
        // Les points d'un QR code sont les centres des carrés de repère : il faut plus de marge.
        val margin = size * if (result.barcodeFormat == BarcodeFormat.QR_CODE) 0.22f else 0.08f
        minX -= margin; maxX += margin; minY -= margin; maxY += margin
        val x0 = minX.coerceAtLeast(0f)
        val y0 = minY.coerceAtLeast(0f)
        val x1 = maxX.coerceAtMost(page.width)
        val y1 = maxY.coerceAtMost(page.height)
        if (x1 - x0 <= 1f || y1 - y0 <= 1f) return null
        return FoundCode(result.text.orEmpty(), result.barcodeFormat, x0, y0, x1, y1)
    }

    /**
     * Code Aztec trouvé dans une fenêtre de la page, avec la position (x, y) de cette fenêtre.
     * Le détecteur Aztec de ZXing part du centre de l'image : on fait donc glisser une fenêtre
     * sur la page pour qu'un code finisse au centre de l'une d'elles.
     */
    private fun slidingSearch(source: LuminanceSource, check: () -> Unit): Pair<Result, Pair<Int, Int>>? {
        val w = source.width
        val h = source.height
        val aztec = listOf<Reader>(AztecReader())
        for (frac in listOf(0.30f, 0.45f, 0.22f)) {
            val win = (w * frac).toInt()
            val step = max(8, win / 6)
            var y = 0
            while (true) {
                check()
                var x = 0
                while (true) {
                    val cw = min(win, w - x)
                    val ch = min(win, h - y)
                    if (cw > 40 && ch > 40) {
                        tryReaders(source.crop(x, y, cw, ch), aztec)?.let { return it to (x to y) }
                    }
                    if (x + win >= w) break
                    x += step
                }
                if (y + win >= h) break
                y += step
            }
        }
        return null
    }
}
