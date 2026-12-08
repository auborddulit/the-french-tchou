@file:Suppress("UNUSED_PARAMETER")
package android.content
import java.io.File
interface SharedPreferences {
    fun getString(k: String, d: String?): String?
    fun getBoolean(k: String, d: Boolean): Boolean
    fun getInt(k: String, d: Int): Int
    fun edit(): Editor
    interface Editor { fun putString(k: String, v: String?): Editor; fun putBoolean(k: String, v: Boolean): Editor; fun putInt(k: String, v: Int): Editor; fun apply() }
}
abstract class Context {
    abstract val filesDir: File
    abstract val cacheDir: File
    abstract fun getDatabasePath(n: String): File
    abstract fun getSharedPreferences(n: String, m: Int): SharedPreferences
    abstract fun <T> getSystemService(c: Class<T>): T?
    companion object { const val MODE_PRIVATE = 0 }
}
class ContentValues { fun put(k: String, v: String) {}; fun put(k: String, v: Long) {} }
