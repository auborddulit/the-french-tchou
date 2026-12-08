@file:Suppress("UNUSED_PARAMETER")
package android.database.sqlite
import java.io.File
interface Cursor : java.io.Closeable { fun moveToFirst(): Boolean; fun moveToNext(): Boolean; fun getString(i: Int): String; fun getInt(i: Int): Int; fun getLong(i: Int): Long }
abstract class SQLiteStatement { abstract fun bindLong(i: Int, v: Long); abstract fun bindString(i: Int, v: String); abstract fun executeInsert(): Long; abstract fun execute() }
abstract class SQLiteDatabase {
    abstract val isOpen: Boolean
    abstract fun rawQuery(q: String, a: Array<String>?): Cursor
    abstract fun execSQL(q: String)
    abstract fun close()
    abstract fun compileStatement(q: String): SQLiteStatement
    abstract fun beginTransaction(); abstract fun setTransactionSuccessful(); abstract fun endTransaction()
    abstract fun insert(t: String, n: String?, v: android.content.ContentValues): Long
    companion object {
        const val OPEN_READONLY = 1
        fun openDatabase(p: String, f: Any?, flags: Int): SQLiteDatabase = TODO()
        fun openOrCreateDatabase(f: File, x: Any?): SQLiteDatabase = TODO()
    }
}
