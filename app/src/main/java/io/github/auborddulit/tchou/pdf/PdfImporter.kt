package io.github.auborddulit.tchou.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.Reader
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.aztec.AztecReader
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.datamatrix.DataMatrixReader
import com.google.zxing.pdf417.PDF417Reader
import com.google.zxing.qrcode.QRCodeReader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Un billet trouvé dans une page du PDF, prêt à être vérifié par l'utilisateur. */
data class TicketDraft(
    val pageIndex: Int,
    val parsed: ParsedTicket,
    val rawText: String,
    val barcodeText: String?,
    /** Image PNG du code, dans le cache, ou null si aucun code n'a été trouvé. */
    val barcodePng: File?,
)

data class ImportResult(
    /** Copie du PDF dans le cache. */
    val pdf: File,
    val displayName: String,
    val drafts: List<TicketDraft>,
)

class ImportException(message: String, cause: Throwable? = null) : Exception(message, cause)

object PdfImporter {

    private const val SCAN_SCALE = 2.5f      // ≈ 180 dpi pour chercher le code
    private const val CODE_SIZE_PX = 1024f   // taille du code découpé

    suspend fun import(context: Context, uri: Uri, displayName: String?): ImportResult = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "import").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val pdf = File(dir, "billet-${UUID.randomUUID()}.pdf")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                pdf.outputStream().use { input.copyTo(it) }
            } ?: throw ImportException("Impossible d'ouvrir le fichier.")
        } catch (e: SecurityException) {
            throw ImportException("Tchou n'a pas le droit de lire ce fichier.", e)
        }

        val texts = try {
            extractTexts(pdf)
        } catch (e: Exception) {
            throw ImportException("Ce fichier n'est pas un PDF lisible.", e)
        }

        val drafts = mutableListOf<TicketDraft>()
        try {
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    for (i in 0 until renderer.pageCount) {
                        val text = texts.getOrElse(i) { "" }
                        val code = renderer.openPage(i).use { page -> findAndCropCode(page, File(dir, "code-$i.png")) }
                        drafts += TicketDraft(i, TicketParser.parse(text), text, code?.first, code?.second)
                    }
                }
            }
        } catch (e: SecurityException) {
            throw ImportException("Ce PDF est protégé par un mot de passe.", e)
        } catch (e: java.io.IOException) {
            throw ImportException("Ce fichier n'est pas un PDF lisible.", e)
        }

        // On garde les pages qui ressemblent à un billet : un code, ou au moins un horaire.
        val useful = drafts.filter { it.barcodePng != null || it.parsed.departureTime.isNotEmpty() }
        ImportResult(pdf, displayName ?: "billet.pdf", useful.ifEmpty { drafts.take(1) })
    }

    // ------------------------------------------------------------------ texte

    /** Texte de chaque page, colonne par colonne (comme on le lit). */
    private fun extractTexts(pdf: File): List<String> {
        PDDocument.load(pdf).use { doc ->
            return (1..doc.numberOfPages).map { n ->
                val stripper = PositionalTextStripper()
                stripper.startPage = n
                stripper.endPage = n
                stripper.getText(doc)
                stripper.buildText()
            }
        }
    }

    /**
     * PDFBox fusionne en une seule ligne des textes situés à la même hauteur mais dans des
     * colonnes différentes (« PERPIGNAN    MONTPELLIER »). On récupère donc chaque caractère
     * avec sa position, et on coupe les lignes là où l'espace est très grand.
     */
    private class PositionalTextStripper : PDFTextStripper() {
        private data class Glyph(val x: Float, val y: Float, val w: Float, val h: Float, val s: String)

        private val glyphs = mutableListOf<Glyph>()

        override fun processTextPosition(text: TextPosition) {
            val s = text.unicode ?: return
            val h = max(text.heightDir, text.fontSizeInPt * 0.7f).coerceAtLeast(1f)
            glyphs += Glyph(text.xDirAdj, text.yDirAdj, text.widthDirAdj, h, s)
        }

        fun buildText(): String {
            if (glyphs.isEmpty()) return ""
            // Supprime les doublons (texte « gras » dessiné deux fois).
            val unique = glyphs.distinctBy { Triple(it.s, (it.x * 2).toInt(), (it.y * 2).toInt()) }
            val sorted = unique.sortedWith(compareBy({ it.y }, { it.x }))
            val lines = mutableListOf<MutableList<Glyph>>()
            for (g in sorted) {
                val line = lines.lastOrNull()
                if (line != null && abs(line.first().y - g.y) <= 0.45f * min(line.first().h, g.h)) line += g
                else lines += mutableListOf(g)
            }
            val out = StringBuilder()
            for (line in lines) {
                val byX = line.sortedBy { it.x }
                val seg = StringBuilder()
                var prevEnd = Float.NaN
                for (g in byX) {
                    if (!prevEnd.isNaN()) {
                        val gap = g.x - prevEnd
                        when {
                            gap > 1.6f * g.h -> { // nouvelle colonne
                                out.appendLine(seg.toString().trim()); seg.clear()
                            }
                            gap > 0.18f * g.h && !seg.endsWith(" ") && g.s != " " -> seg.append(' ')
                        }
                    }
                    seg.append(g.s)
                    prevEnd = g.x + g.w
                }
                out.appendLine(seg.toString().trim())
            }
            return out.toString()
        }
    }

    // ------------------------------------------------------------------ code

    private val READERS: List<Pair<Reader, BarcodeFormat>> = listOf(
        AztecReader() to BarcodeFormat.AZTEC,
        PDF417Reader() to BarcodeFormat.PDF_417,
        DataMatrixReader() to BarcodeFormat.DATA_MATRIX,
        QRCodeReader() to BarcodeFormat.QR_CODE,
    )

    /** Cherche le code du billet (Aztec en priorité), le redessine en haute définition et l'enregistre en PNG. */
    private fun findAndCropCode(page: PdfRenderer.Page, out: File): Pair<String, File>? {
        val w = (page.width * SCAN_SCALE).toInt()
        val h = (page.height * SCAN_SCALE).toInt()
        val scan = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        scan.eraseColor(Color.WHITE)
        page.render(scan, null, Matrix().apply { setScale(SCAN_SCALE, SCAN_SCALE) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        val pixels = IntArray(w * h)
        scan.getPixels(pixels, 0, w, 0, 0, w, h)
        scan.recycle()
        val source = RGBLuminanceSource(w, h, pixels)

        val result = decode(source) ?: return null
        val pts = result.resultPoints?.filterNotNull().orEmpty()
        if (pts.isEmpty()) return null

        var minX = pts.minOf { it.x }; var maxX = pts.maxOf { it.x }
        var minY = pts.minOf { it.y }; var maxY = pts.maxOf { it.y }
        val size = max(maxX - minX, maxY - minY)
        // Les points d'un QR code sont les centres des carrés de repère : il faut plus de marge.
        val margin = size * if (result.barcodeFormat == BarcodeFormat.QR_CODE) 0.22f else 0.08f
        minX -= margin; maxX += margin; minY -= margin; maxY += margin

        // Retour en coordonnées de la page (points PDF), dans les limites de la page.
        val x0 = (minX / SCAN_SCALE).coerceAtLeast(0f)
        val y0 = (minY / SCAN_SCALE).coerceAtLeast(0f)
        val x1 = (maxX / SCAN_SCALE).coerceAtMost(page.width.toFloat())
        val y1 = (maxY / SCAN_SCALE).coerceAtMost(page.height.toFloat())
        val wPt = x1 - x0
        val hPt = y1 - y0
        if (wPt <= 1f || hPt <= 1f) return null

        val k = CODE_SIZE_PX / max(wPt, hPt)
        val crop = Bitmap.createBitmap(ceil(wPt * k).toInt(), ceil(hPt * k).toInt(), Bitmap.Config.ARGB_8888)
        crop.eraseColor(Color.WHITE)
        val m = Matrix().apply { setTranslate(-x0, -y0); postScale(k, k) }
        page.render(crop, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        out.outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        crop.recycle()
        return result.text.orEmpty() to out
    }

    private fun decode(source: LuminanceSource): Result? {
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
        for (binarizer in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))) {
            val bitmap = BinaryBitmap(binarizer)
            for ((reader, _) in READERS) {
                try {
                    return reader.decode(bitmap, hints)
                } catch (_: ReaderException) {
                } catch (_: IllegalArgumentException) {
                } finally {
                    reader.reset()
                }
            }
        }
        return null
    }
}
