package io.github.auborddulit.tchou.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.auborddulit.tchou.data.Ticket
import io.github.auborddulit.tchou.data.TicketRepository
import io.github.auborddulit.tchou.pdf.ImportException
import io.github.auborddulit.tchou.pdf.ImportResult
import io.github.auborddulit.tchou.pdf.PdfImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface ImportState {
    data object Idle : ImportState
    data class Loading(val name: String?) : ImportState
    data class Ready(val result: ImportResult, val forms: List<TicketForm>) : ImportState
    data class Failed(val message: String) : ImportState
}

/** Import en cours (partagé entre l'activité, qui reçoit le PDF, et l'écran d'import). */
class ImportSession(private val context: Context, private val repo: TicketRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<ImportState>(ImportState.Idle)
    val state: StateFlow<ImportState> = _state.asStateFlow()

    fun start(uri: Uri) {
        val name = displayName(uri)
        _state.value = ImportState.Loading(name)
        scope.launch {
            _state.value = try {
                val result = PdfImporter.import(context, uri, name)
                ImportState.Ready(result, result.drafts.map { TicketForm.from(it.parsed) })
            } catch (e: ImportException) {
                ImportState.Failed(e.message ?: "Import impossible.")
            } catch (e: Exception) {
                ImportState.Failed("Import impossible : ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun updateForm(index: Int, form: TicketForm) {
        val s = _state.value as? ImportState.Ready ?: return
        _state.value = s.copy(forms = s.forms.toMutableList().also { it[index] = form })
    }

    fun cancel() {
        _state.value = ImportState.Idle
    }

    /** Enregistre tous les billets du PDF. Renvoie l'identifiant du premier. */
    suspend fun saveAll(): String? {
        val s = _state.value as? ImportState.Ready ?: return null
        var firstId: String? = null
        withContext(Dispatchers.IO) {
            s.result.drafts.forEachIndexed { i, draft ->
                val id = UUID.randomUUID().toString()
                val dir = repo.dirOf(id)
                s.result.pdf.copyTo(File(dir, "billet.pdf"), overwrite = true)
                val code = draft.barcodePng?.takeIf { it.exists() }?.let { png ->
                    png.copyTo(File(dir, "code.png"), overwrite = true); "code.png"
                }
                val ticket = s.forms[i].toTicket(
                    Ticket(id = id, barcodeText = draft.barcodeText, barcodeImage = code, pdfFile = "billet.pdf")
                )
                repo.save(ticket)
                if (firstId == null) firstId = id
            }
        }
        _state.value = ImportState.Idle
        return firstId
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
