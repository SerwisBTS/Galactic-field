package pl.galactic.field

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

data class Obiekt(
    val nazwa: String,
    val kod: String,
    val bank: Int,
    val przycisk: Int,
    val kanal: Int
)

/**
 * Lookup w kopii galactic.db (z assets). Tylko odczyt, tabela `obiekty`.
 */
class Db(private val ctx: Context) {
    private var db: SQLiteDatabase? = null

    private fun ensure(): SQLiteDatabase? {
        db?.let { return it }
        return try {
            val out = File(ctx.filesDir, "galactic.db")
            if (!out.exists()) {
                ctx.assets.open("galactic.db").use { input ->
                    out.outputStream().use { input.copyTo(it) }
                }
            }
            SQLiteDatabase.openDatabase(out.path, null, SQLiteDatabase.OPEN_READONLY).also { db = it }
        } catch (e: Exception) {
            null
        }
    }

    fun search(query: String, limit: Int = 30): List<Obiekt> {
        val d = ensure() ?: return emptyList()
        val like = "%" + query.trim() + "%"
        val out = ArrayList<Obiekt>()
        try {
            val c = d.rawQuery(
                "SELECT nazwa, kod, bank, kanal, przycisk FROM obiekty " +
                    "WHERE galactic=1 AND kod IS NOT NULL AND kod!='' AND nazwa LIKE ? " +
                    "ORDER BY nazwa LIMIT ?",
                arrayOf(like, limit.toString())
            )
            c.use {
                while (it.moveToNext()) {
                    out.add(
                        Obiekt(
                            nazwa = it.getString(0) ?: "",
                            kod = it.getString(1) ?: "",
                            bank = if (it.isNull(2)) 1 else it.getInt(2),
                            kanal = if (it.isNull(3)) 1 else it.getInt(3),
                            przycisk = if (it.isNull(4)) 1 else it.getInt(4)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return out
    }
}
