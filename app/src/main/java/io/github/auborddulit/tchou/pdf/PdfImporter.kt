package io.github.auborddulit.tchou.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.zxing.LuminanceSource
import com.google.zxing.RGBLuminanceSource
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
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

    private const val CODE_SIZE_PX = 1024f   // taille du code découpé
    private const val MAX_PAGES = 20         // au-delà, ce n'est pas un billet : les pages suivantes sont ignorées

    /** Dossier de travail des imports (vidé au début de chaque nouvel import). */
    fun workDir(context: Context, clear: Boolean): File {
        val dir = File(context.cacheDir, "import").apply { mkdirs() }
        if (clear) dir.listFiles()?.forEach { it.deleteRecursively() }
        return dir
    }

    suspend fun import(context: Context, uri: Uri, displayName: String?, dir: File): ImportResult = withContext(Dispatchers.IO) {
        // PDFBox est préparé au premier import, et non au lancement de l'appli.
        PDFBoxResourceLoader.init(context.applicationContext)
        // Import annulé : on s'arrête à la page (ou à la bande de page) suivante.
        val check: () -> Unit = { ensureActive() }
        val key = UUID.randomUUID().toString()
        val pdf = File(dir, "billet-$key.pdf")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                pdf.outputStream().use { input.copyTo(it) }
            } ?: throw ImportException("Impossible d'ouvrir le fichier.")
        } catch (e: SecurityException) {
            throw ImportException("Tchou n'a pas le droit de lire ce fichier.", e)
        }

        val drafts = mutableListOf<TicketDraft>()
        val doc = try {
            PDDocument.load(pdf)
        } catch (e: Exception) {
            throw ImportException("Ce fichier n'est pas un PDF lisible (ou il est protégé par un mot de passe).", e)
        }
        doc.use {
            try {
                ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        for (i in 0 until min(renderer.pageCount, MAX_PAGES)) {
                            check()
                            val text = runCatching { extractText(doc, i + 1) }.getOrDefault("")
                            val parsed = TicketParser.parse(text)
                            val out = File(dir, "code-$key-$i.png")
                            // 1. Le code est souvent une image intégrée au PDF : on la lit telle quelle.
                            val code = runCatching { findEmbeddedCode(doc, i, out) }.getOrNull()
                                // 2. Sinon (code dessiné en vectoriel, comme sur les billets OUIGO), on cherche dans la page.
                                //    La recherche fine, plus longue, est réservée aux pages qui ressemblent à un billet.
                                ?: renderer.openPage(i).use { page ->
                                    findAndCropCode(page, out, fine = parsed.departureTime.isNotEmpty(), check = check)
                                }
                            drafts += TicketDraft(i, parsed, text, code?.first, code?.second)
                        }
                    }
                }
            } catch (e: SecurityException) {
                throw ImportException("Ce PDF est protégé par un mot de passe.", e)
            } catch (e: java.io.IOException) {
                throw ImportException("Ce fichier n'est pas un PDF lisible.", e)
            }
        }

        // On garde les pages qui ressemblent à un billet : un code, ou au moins un horaire.
        val useful = drafts.filter { it.barcodePng != null || it.parsed.departureTime.isNotEmpty() }
        ImportResult(pdf, displayName ?: "billet.pdf", useful.ifEmpty { drafts.take(1) })
    }

    // ------------------------------------------------------------------ texte

    /** Texte d'une page, colonne par colonne (comme on le lit). */
    private fun extractText(doc: PDDocument, pageNumber: Int): String {
        val stripper = PositionalTextStripper()
        stripper.startPage = pageNumber
        stripper.endPage = pageNumber
        stripper.getText(doc)
        return stripper.buildText()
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

    private fun luminance(bmp: Bitmap): RGBLuminanceSource {
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return RGBLuminanceSource(bmp.width, bmp.height, px)
    }

    /** Les images intégrées à la page (et aux formulaires qu'elle contient). */
    private fun pageImages(res: PDResources?, depth: Int = 0, out: MutableList<PDImageXObject> = mutableListOf()): List<PDImageXObject> {
        if (res == null || depth > 2) return out
        for (name in res.xObjectNames) {
            when (val xo = runCatching { res.getXObject(name) }.getOrNull()) {
                is PDImageXObject -> out += xo
                is PDFormXObject -> pageImages(xo.resources, depth + 1, out)
                else -> {}
            }
        }
        return out
    }

    private fun findEmbeddedCode(doc: PDDocument, pageIndex: Int, out: File): Pair<String, File>? {
        // Une image de code peut être toute petite : un pixel par module (21 modules pour le plus petit QR code).
        val images = pageImages(doc.getPage(pageIndex).resources)
            .filter { it.width in 20..2500 && it.height in 20..2500 }
        for (wantQr in listOf(false, true)) {
            for (img in images) {
                val raw = runCatching { img.image }.getOrNull() ?: continue
                // Image posée sur fond blanc (gère la transparence).
                val flat = Bitmap.createBitmap(raw.width, raw.height, Bitmap.Config.ARGB_8888)
                Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(raw, 0f, 0f, null) }
                val px = IntArray(flat.width * flat.height)
                flat.getPixels(px, 0, flat.width, 0, 0, flat.width, flat.height)
                val r = CodeFinder.decodeImage(px, flat.width, flat.height, wantQr)
                if (r != null) {
                    saveSharp(flat, out)
                    flat.recycle()
                    return r.text.orEmpty() to out
                }
                flat.recycle()
            }
        }
        return null
    }

    /** Agrandit l'image du code sans la flouter, avec une marge blanche. */
    private fun saveSharp(code: Bitmap, out: File) {
        val factor = max(1, (CODE_SIZE_PX / max(code.width, code.height)).toInt())
        val w = code.width * factor
        val h = code.height * factor
        val m = (max(w, h) * 0.06f).toInt()
        val big = Bitmap.createBitmap(w + 2 * m, h + 2 * m, Bitmap.Config.ARGB_8888)
        Canvas(big).apply {
            drawColor(Color.WHITE)
            drawBitmap(code, Rect(0, 0, code.width, code.height), Rect(m, m, m + w, m + h), Paint().apply { isFilterBitmap = false; isAntiAlias = false })
        }
        out.outputStream().use { big.compress(Bitmap.CompressFormat.PNG, 100, it) }
        big.recycle()
    }

    /** La page du PDF, dessinée par Android à l'échelle demandée. */
    private class RendererRaster(private val page: PdfRenderer.Page) : PageRaster {
        override val width: Float get() = page.width.toFloat()
        override val height: Float get() = page.height.toFloat()

        override fun render(x0: Float, y0: Float, w: Float, h: Float, scale: Float): LuminanceSource {
            val bmp = Bitmap.createBitmap(
                ceil(w * scale).toInt().coerceAtLeast(1), ceil(h * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888,
            )
            bmp.eraseColor(Color.WHITE)
            val m = Matrix().apply { setTranslate(-x0, -y0); postScale(scale, scale) }
            page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return luminance(bmp).also { bmp.recycle() }
        }
    }

    /** Cherche le code dans la page (voir [CodeFinder.find]), puis le redessine en haute définition. */
    private fun findAndCropCode(page: PdfRenderer.Page, out: File, fine: Boolean, check: () -> Unit): Pair<String, File>? {
        val found = CodeFinder.find(RendererRaster(page), fine, check) ?: return null
        val wPt = found.x1 - found.x0
        val hPt = found.y1 - found.y0
        val k = CODE_SIZE_PX / max(wPt, hPt)
        val crop = Bitmap.createBitmap(ceil(wPt * k).toInt(), ceil(hPt * k).toInt(), Bitmap.Config.ARGB_8888)
        crop.eraseColor(Color.WHITE)
        val m = Matrix().apply { setTranslate(-found.x0, -found.y0); postScale(k, k) }
        page.render(crop, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        out.outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        crop.recycle()
        return found.text to out
    }
}
