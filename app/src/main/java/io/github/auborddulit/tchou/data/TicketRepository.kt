package io.github.auborddulit.tchou.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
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

    companion object {
        // Identifiants et noms de fichier servent à construire des chemins : rien qui permette d'en sortir (« .. », « / »).
        private val SAFE_ID = Regex("""[A-Za-z0-9_-]{1,64}""")
        private val SAFE_FILE = Regex("""[A-Za-z0-9_-][A-Za-z0-9._-]{0,63}""")
        fun safeId(id: String) = SAFE_ID.matches(id)
        fun safeFile(name: String) = SAFE_FILE.matches(name)

        /** Écarte les billets dont l'identifiant n'est pas sûr, et oublie les noms de fichier qui ne le sont pas. */
        fun sanitize(list: List<Ticket>): List<Ticket> = list.filter { safeId(it.id) }.map { t ->
            if (t.barcodeImage?.let(::safeFile) != false && t.pdfFile?.let(::safeFile) != false) t
            else t.copy(barcodeImage = t.barcodeImage?.takeIf(::safeFile), pdfFile = t.pdfFile?.takeIf(::safeFile))
        }
    }

    /** Une seule écriture de la liste à la fois : sans lui, deux enregistrements simultanés se marchent dessus. */
    private val lock = Mutex()

    private val _tickets = MutableStateFlow(load())
    val tickets: StateFlow<List<Ticket>> = _tickets.asStateFlow()

    private fun load(): List<Ticket> {
        if (!indexFile.exists()) return emptyList()
        return try {
            sanitize(json.decodeFromString<List<Ticket>>(indexFile.readText()))
        } catch (e: Exception) {
            // Liste illisible : on la met de côté au lieu de l'écraser au prochain enregistrement.
            // Les PDF et les codes restent dans files/tickets/.
            runCatching {
                indexFile.copyTo(File(root, "tickets.json.illisible-${System.currentTimeMillis()}"), overwrite = true)
            }
            emptyList()
        }
    }

    /** Écrit la liste dans un fichier temporaire, puis le met à la place de l'ancien d'un seul geste. À appeler sous [lock]. */
    private fun persist(list: List<Ticket>) {
        val tmp = File(root, "tickets.json.tmp")
        tmp.writeText(json.encodeToString(list))
        try {
            Files.move(tmp.toPath(), indexFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            tmp.delete()
            throw IOException("Impossible d'enregistrer la liste des billets.", e)
        }
        _tickets.value = list
    }

    fun get(id: String): Ticket? = _tickets.value.firstOrNull { it.id == id }

    /** Dossier du billet, créé s'il le faut (pour y écrire). */
    fun dirOf(id: String): File = File(ticketsDir, id).apply { mkdirs() }

    fun barcodeFile(t: Ticket): File? = t.barcodeImage?.let { File(File(ticketsDir, t.id), it) }?.takeIf { it.exists() }

    fun pdfFile(t: Ticket): File? = t.pdfFile?.let { File(File(ticketsDir, t.id), it) }?.takeIf { it.exists() }

    suspend fun save(ticket: Ticket) = withContext(Dispatchers.IO) {
        lock.withLock { persist(_tickets.value.filterNot { it.id == ticket.id } + ticket) }
    }

    /**
     * Modifie le billet [id] à partir de sa version la plus récente (et non d'une copie lue plus tôt,
     * qui effacerait ce qui a été enregistré entre-temps). Renvoie le billet modifié, ou null s'il n'existe plus.
     */
    suspend fun update(id: String, transform: (Ticket) -> Ticket): Ticket? = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = _tickets.value.firstOrNull { it.id == id } ?: return@withLock null
            val updated = transform(current).copy(id = id)
            persist(_tickets.value.map { if (it.id == id) updated else it })
            updated
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            persist(_tickets.value.filterNot { it.id == id })
            if (safeId(id)) File(ticketsDir, id).deleteRecursively()
        }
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
                    imported = sanitize(json.decodeFromString<List<Ticket>>(zip.readBytes().decodeToString()))
                } else if (e.name.startsWith("tickets/")) {
                    // Seulement tickets/<identifiant>/<fichier>.
                    val parts = e.name.split('/')
                    if (parts.size != 3 || !safeId(parts[1]) || !safeFile(parts[2])) continue
                    val dest = File(root, e.name)
                    // Refuse tout chemin qui sortirait du dossier des billets.
                    if (!dest.canonicalPath.startsWith(canonicalTickets)) continue
                    dest.parentFile?.mkdirs()
                    dest.outputStream().use { zip.copyTo(it) }
                }
            }
        }
        val ids = imported.map { it.id }.toSet()
        lock.withLock { persist(_tickets.value.filterNot { it.id in ids } + imported) }
        imported.size
    }
}
