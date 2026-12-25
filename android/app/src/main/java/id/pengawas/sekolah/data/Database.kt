package id.pengawas.sekolah.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Database(private val context: Context) :
    SQLiteOpenHelper(context, "pengawas.db", null, 1) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        for (file in listOf("schema.sql", "seed.sql")) {
            val script = context.assets.open(file).bufferedReader().use { it.readText() }
            splitSql(script)
                .filterNot { it.startsWith("PRAGMA", ignoreCase = true) }
                .forEach(db::execSQL)
        }
    }

    // Versi 1: belum ada migrasi.
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}
