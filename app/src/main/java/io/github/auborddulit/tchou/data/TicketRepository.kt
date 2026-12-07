package io.github.auborddulit.tchou.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Stockage des billets, uniquement sur le téléphone :
 *  files/tickets.json            la liste des billets
 *  files/tickets/<id>/billet.pdf le PDF d'origine
 *  files/tickets/<id>/code.png   le code Aztec / QR découpé dans le PDF
 */
class TicketRepository(context: Context) {

    private val root: File = context.filesDir
    private val indexFile = File(root, "tickets.json")
    val ticketsDir = File(root, "tickets").apply { mkdirs() }

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    private val _tickets = MutableStateFlow(load())
    val tickets: StateFlow<List<Ticket>> = _tickets.asStateFlow()

    private fun load(): List<Ticket> = runCatching {
        if (!indexFile.exists()) emptyList()
        else json.decodeFromString<List<Ticket>>(indexFile.readText())
    }.getOrDefault(emptyList())

    private fun persist(list: List<Ticket>) {
        val tmp = File(root, "tickets.json.tmp")
        tmp.writeText(json.encodeToString(list))
        tmp.renameTo(indexFile)
        _tickets.value = list
    }

    fun get(id: String): Ticket? = _tickets.value.firstOrNull { it.id == id }

    fun dirOf(id: String): File = File(ticketsDir, id).apply { mkdirs() }

    fun barcodeFile(t: Ticket): File? = t.barcodeImage?.let { File(dirOf(t.id), it) }?.takeIf { it.exists() }

    fun pdfFile(t: Ticket): File? = t.pdfFile?.let { File(dirOf(t.id), it) }?.takeIf { it.exists() }

    suspend fun save(ticket: Ticket) = withContext(Dispatchers.IO) {
        val list = _tickets.value.filterNot { it.id == ticket.id } + ticket
        persist(list)
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        File(ticketsDir, id).deleteRecursively()
        persist(_tickets.value.filterNot { it.id == id })
    }

    /** Sauvegarde : un ZIP avec la liste et tous les fichiers. */
    suspend fun exportTo(out: OutputStream) = withContext(Dispatchers.IO) {
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("tickets.json"))
            zip.write(json.encodeToString(_tickets.value).toByteArray())
            zip.closeEntry()
            ticketsDir.walkTopDown().filter { it.isFile }.forEach { f ->
                val rel = f.relativeTo(root).invariantSeparatorsPath
                zip.putNextEntry(ZipEntry(rel))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Restauration : ajoute les billets de la sauvegarde (ceux déjà présents sont remplacés). Renvoie leur nombre. */
    suspend fun importFrom(input: InputStream): Int = withContext(Dispatchers.IO) {
        var imported: List<Ticket> = emptyList()
        val canonicalTickets = ticketsDir.canonicalPath + File.separator
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.isDirectory) continue
                if (e.name == "tickets.json") {
                    imported = json.decodeFromString(zip.readBytes().decodeToString())
                } else if (e.name.startsWith("tickets/")) {
                    val dest = File(root, e.name)
                    // Refuse tout chemin qui sortirait du dossier des billets.
                    if (!dest.canonicalPath.startsWith(canonicalTickets)) continue
                    dest.parentFile?.mkdirs()
                    dest.outputStream().use { zip.copyTo(it) }
                }
            }
        }
        val ids = imported.map { it.id }.toSet()
        persist(_tickets.value.filterNot { it.id in ids } + imported)
        imported.size
    }
}
