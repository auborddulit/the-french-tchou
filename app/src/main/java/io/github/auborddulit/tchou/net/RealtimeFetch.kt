package io.github.auborddulit.tchou.net

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.FilterInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.util.zip.GZIPInputStream

/** Ce qu'une demande de temps réel a le droit de télécharger. */
enum class RtFetch {
    /** Actualisation automatique : téléchargé si le dernier temps réel a plus de 2 minutes. */
    AUTO,

    /** Mode manuel, sans appui : rien n'est téléchargé, seul le dernier temps réel connu sert. */
    OFFLINE,

    /** Appui sur « Actualiser » : téléchargé (sauf s'il vient de l'être, voir [FeedCache]). */
    NOW,
}

/**
 * Dernier flux temps réel téléchargé, gardé en mémoire seulement (perdu à la fermeture de l'appli).
 * [download] n'est appelé qu'en [RtFetch.AUTO] (flux absent ou de plus de [maxAgeMs])
 * et en [RtFetch.NOW] (flux absent ou de plus de [justNowMs] : un double appui, ou plusieurs
 * trains actualisés d'un coup, ne téléchargent qu'une fois). Jamais en [RtFetch.OFFLINE].
 */
class FeedCache<T : Any>(
    private val download: suspend () -> T,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxAgeMs: Long = 120_000,
    private val justNowMs: Long = 10_000,
) {
    private val lock = Mutex()
    private var value: T? = null

    /** Heure du dernier téléchargement réussi (millisecondes POSIX), 0 s'il n'y en a pas eu. */
    @Volatile
    var takenAt: Long = 0
        private set

    /** Le flux, téléchargé si [fetch] le permet et qu'il le faut ; null si aucun flux n'est connu. */
    suspend fun get(fetch: RtFetch): T? = lock.withLock {
        val age = clock() - takenAt
        val due = when (fetch) {
            RtFetch.OFFLINE -> false
            RtFetch.AUTO -> value == null || age > maxAgeMs
            RtFetch.NOW -> value == null || age > justNowMs
        }
        if (due) {
            value = download()
            takenAt = clock()
        }
        value
    }

    /** Le dernier flux connu, sans rien télécharger. */
    fun peek(): T? = value
}

/** Flux qui compte les octets lus. */
class CountingInputStream(inner: InputStream) : FilterInputStream(inner) {
    var count = 0L
        private set

    override fun read(): Int = super.read().also { if (it >= 0) count++ }
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count += it }
    override fun skip(n: Long): Long = super.skip(n).also { count += it }
}

/**
 * Lecture d'une réponse en comptant le volume téléchargé : la compression gzip est demandée et
 * défaite ici, pour compter les octets reçus (et non le contenu décompressé, bien plus gros).
 * Le compte ne comprend ni les en-têtes ni le chiffrement : c'est un volume approximatif.
 */
object Download {
    fun acceptGzip(conn: HttpURLConnection) = conn.setRequestProperty("Accept-Encoding", "gzip")

    /** Contenu de [stream] (encodé selon [encoding]) ; [onBytes] reçoit le nombre d'octets lus, même en cas d'erreur. */
    fun body(stream: InputStream, encoding: String?, onBytes: (Long) -> Unit): ByteArray {
        val counted = CountingInputStream(stream)
        try {
            val input = if (encoding.equals("gzip", ignoreCase = true)) GZIPInputStream(counted) else counted
            return input.use { it.readBytes() }
        } finally {
            onBytes(counted.count)
        }
    }
}
