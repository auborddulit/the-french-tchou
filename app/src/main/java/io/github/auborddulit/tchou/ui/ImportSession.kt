package io.github.auborddulit.tchou.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.TicketRepository
import io.github.auborddulit.tchou.pdf.ImportException
import io.github.auborddulit.tchou.pdf.PdfImporter
import io.github.auborddulit.tchou.pdf.TicketDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Un billet trouvé dans un des PDF importés. */
data class ImportItem(
    val draft: TicketDraft,
    val pdf: File,
    val fileName: String,
)

sealed interface ImportState {
    data object Idle : ImportState
    /** Lecture du fichier n° [current] sur [total]. */
    data class Loading(val name: String?, val current: Int, val total: Int) : ImportState
    /**
     * Billets à valider un par un. [index] est le billet affiché ; [failedFiles] les fichiers
     * illisibles ; [savedIds] les billets déjà enregistrés.
     */
    data class Ready(
        val items: List<ImportItem>,
        val forms: List<TicketForm>,
        val index: Int = 0,
        val failedFiles: List<String> = emptyList(),
        val savedIds: List<String> = emptyList(),
    ) : ImportState {
        val current: ImportItem get() = items[index]
        val isLast: Boolean get() = index >= items.lastIndex
    }
    data class Failed(val message: String) : ImportState
    /** Fin de l'import : billets enregistrés. */
    data class Done(val savedIds: List<String>) : ImportState
}

/** Import en cours (partagé entre l'activité, qui reçoit les PDF, et l'écran d'import). */
class ImportSession(
    private val context: Context,
    private val repo: TicketRepository,
    private val trains: io.github.auborddulit.tchou.data.TrainService,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<ImportState>(ImportState.Idle)
    val state: StateFlow<ImportState> = _state.asStateFlow()
    private var job: Job? = null
    /** Un enregistrement est en cours : on ne passe pas au billet suivant avant qu'il soit fini. */
    private var saving = false

    fun start(uris: List<Uri>) {
        if (uris.isEmpty()) return
        job?.cancel()
        val dir = PdfImporter.workDir(context, clear = true)
        _state.value = ImportState.Loading(displayName(uris[0]), 1, uris.size)
        job = scope.launch {
            val items = mutableListOf<ImportItem>()
            val failed = mutableListOf<String>()
            var lastError: String? = null
            uris.forEachIndexed { n, uri ->
                val name = displayName(uri)
                _state.value = ImportState.Loading(name, n + 1, uris.size)
                try {
                    val result = PdfImporter.import(context, uri, name, dir)
                    result.drafts.forEach { items += ImportItem(it, result.pdf, result.displayName) }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e   // import annulé : ce n'est pas un fichier illisible
                } catch (e: ImportException) {
                    failed += name ?: "PDF ${n + 1}"; lastError = e.message
                } catch (e: Exception) {
                    failed += name ?: "PDF ${n + 1}"; lastError = e.message ?: e.javaClass.simpleName
                } catch (e: OutOfMemoryError) {
                    failed += name ?: "PDF ${n + 1}"; lastError = "Ce PDF est trop grand pour être lu sur ce téléphone."
                }
            }
            _state.value = if (items.isEmpty()) {
                ImportState.Failed(
                    if (uris.size == 1) lastError ?: "Import impossible."
                    else "Aucun des ${uris.size} fichiers n'a pu être lu.\n${lastError.orEmpty()}"
                )
            } else {
                ImportState.Ready(items, items.map { TicketForm.from(it.draft.parsed) }, failedFiles = failed)
            }
        }
    }

    fun updateForm(form: TicketForm) {
        val s = _state.value as? ImportState.Ready ?: return
        _state.value = s.copy(forms = s.forms.toMutableList().also { it[s.index] = form })
    }

    fun cancel() {
        job?.cancel()
        val s = _state.value
        // Les billets déjà validés restent enregistrés.
        _state.value = if (s is ImportState.Ready && s.savedIds.isNotEmpty()) ImportState.Done(s.savedIds) else ImportState.Idle
        clearWorkDir()
    }

    fun acknowledge() {
        _state.value = ImportState.Idle
        clearWorkDir()
    }

    /** Import terminé : les copies des PDF ne restent pas dans le cache (sauf si un enregistrement les lit encore). */
    private fun clearWorkDir() {
        if (!saving) runCatching { PdfImporter.workDir(context, clear = true) }
    }

    /** « Passer ce billet » : on ne l'enregistre pas. */
    fun skip() {
        if (saving) return
        val s = _state.value as? ImportState.Ready ?: return
        _state.value = if (s.isLast) ImportState.Done(s.savedIds) else s.copy(index = s.index + 1)
    }

    /** « Enregistrer · suivant » : enregistre le billet affiché puis passe au suivant. */
    suspend fun saveCurrent() {
        if (saving) return
        val s = _state.value as? ImportState.Ready ?: return
        saving = true
        try {
            val item = s.current
            val id = UUID.randomUUID().toString()
            withContext(Dispatchers.IO) {
                val dir = repo.dirOf(id)
                item.pdf.copyTo(File(dir, "billet.pdf"), overwrite = true)
                val code = item.draft.barcodePng?.takeIf { it.exists() }?.let { png ->
                    png.copyTo(File(dir, "code.png"), overwrite = true); "code.png"
                }
                val ticket = s.forms[s.index].toTicket(
                    Ticket(id = id, barcodeText = item.draft.barcodeText, barcodeImage = code, pdfFile = "billet.pdf")
                )
                repo.save(ticket)
            }
            // Les arrêts du train sont récupérés une fois, en arrière-plan (si une clé API est réglée).
            trains.fetchStopsInBackground(id)
            val saved = s.savedIds + id
            _state.value = if (s.isLast) ImportState.Done(saved) else s.copy(index = s.index + 1, savedIds = saved)
        } finally {
            saving = false
        }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
