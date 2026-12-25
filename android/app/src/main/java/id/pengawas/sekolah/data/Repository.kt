package id.pengawas.sekolah.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.time.LocalDate
import java.util.UUID

data class School(val id: String, val npsn: String?, val name: String, val principal: String?)
data class Visit(val id: String, val date: String, val stage: String, val filled: Int)
data class Indicator(
    val id: String, val order: Int, val group: String, val component: String,
    val aspect: String, val text: String,
)
data class Answer(val score: Int? = null, val note: String = "", val recommendation: String = "")

val STAGES = listOf(
    "memetakan", "merencanakan", "melaksanakan", "mengevaluasi",
    "mengendalikan", "meningkatkan", "refleksi_akhir",
)
private const val INSTRUMENT = "pemetaan-2025"

class Repository(context: Context) {
    private val helper = Database(context.applicationContext)
    private val db get() = helper.writableDatabase

    private fun <T> query(sql: String, vararg args: String, row: (Cursor) -> T): List<T> =
        db.rawQuery(sql, args).use { c ->
            buildList { while (c.moveToNext()) add(row(c)) }
        }

    private fun newId() = UUID.randomUUID().toString()
    private fun now() = System.currentTimeMillis()

    fun hasSupervisor(): Boolean = query("SELECT id FROM pengawas LIMIT 1") { 1 }.isNotEmpty()

    fun saveSupervisor(name: String, nip: String) {
        db.insertOrThrow("pengawas", null, ContentValues().apply {
            put("id", newId()); put("nama", name); put("nip", nip); put("updated_at", now())
        })
    }

    fun schools(): List<School> = query(
        "SELECT id, npsn, nama, kepsek_nama FROM sekolah WHERE deleted_at IS NULL ORDER BY nama"
    ) { School(it.getString(0), it.getString(1), it.getString(2), it.getString(3)) }

    /** Mengembalikan false jika NPSN sudah dipakai sekolah lain. */
    fun addSchool(name: String, npsn: String, principal: String): Boolean =
        db.insert("sekolah", null, ContentValues().apply {
            put("id", newId()); put("nama", name)
            put("npsn", npsn.ifBlank { null }); put("kepsek_nama", principal.ifBlank { null })
            put("updated_at", now())
        }) != -1L

    fun visits(schoolId: String): List<Visit> = query(
        """SELECT v.id, v.tanggal, v.tahap,
                  (SELECT COUNT(*) FROM jawaban j WHERE j.visitasi_id = v.id AND j.skor IS NOT NULL)
           FROM visitasi v WHERE v.sekolah_id = ? AND v.deleted_at IS NULL
           ORDER BY v.tanggal DESC, v.updated_at DESC""",
        schoolId,
    ) { Visit(it.getString(0), it.getString(1), it.getString(2), it.getInt(3)) }

    fun createVisit(schoolId: String, stage: String): String {
        val supervisor = query("SELECT id FROM pengawas LIMIT 1") { it.getString(0) }.first()
        val id = newId()
        db.insertOrThrow("visitasi", null, ContentValues().apply {
            put("id", id); put("sekolah_id", schoolId); put("pengawas_id", supervisor)
            put("instrumen_id", INSTRUMENT); put("tahap", stage)
            put("tanggal", LocalDate.now().toString()); put("updated_at", now())
        })
        return id
    }

    fun indicators(): List<Indicator> = query(
        """SELECT id, urutan, kelompok, komponen_butir, aspek, teks
           FROM indikator WHERE instrumen_id = ? ORDER BY urutan""",
        INSTRUMENT,
    ) {
        Indicator(
            it.getString(0), it.getInt(1), it.getString(2),
            it.getString(3), it.getString(4), it.getString(5),
        )
    }

    fun answers(visitId: String): Map<String, Answer> = query(
        "SELECT indikator_id, skor, catatan, rekomendasi FROM jawaban WHERE visitasi_id = ?",
        visitId,
    ) {
        it.getString(0) to Answer(
            if (it.isNull(1)) null else it.getInt(1),
            it.getString(2).orEmpty(), it.getString(3).orEmpty(),
        )
    }.toMap()

    fun saveAnswer(visitId: String, indicatorId: String, answer: Answer) {
        val values = ContentValues().apply {
            put("skor", answer.score); put("catatan", answer.note)
            put("rekomendasi", answer.recommendation); put("updated_at", now())
        }
        val changed = db.update(
            "jawaban", values, "visitasi_id = ? AND indikator_id = ?",
            arrayOf(visitId, indicatorId),
        )
        if (changed == 0) {
            values.put("id", newId()); values.put("visitasi_id", visitId)
            values.put("indikator_id", indicatorId); values.put("instrumen_id", INSTRUMENT)
            db.insertOrThrow("jawaban", null, values)
        }
    }
}
