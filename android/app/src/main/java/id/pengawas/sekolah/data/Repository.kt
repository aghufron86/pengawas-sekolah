package id.pengawas.sekolah.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.time.LocalDate
import java.util.UUID

data class School(val id: String, val npsn: String?, val name: String, val principal: String?)
data class Visit(val id: String, val date: String, val stage: String, val filled: Int, val final: Boolean)
data class Indicator(
    val id: String, val order: Int, val group: String, val component: String,
    val aspect: String, val text: String,
)
data class Photo(val id: String, val path: String)
data class Signature(val role: String, val name: String, val path: String)
data class VisitDetail(
    val id: String, val schoolId: String, val date: String, val stage: String, val final: Boolean,
    val schoolName: String, val npsn: String?, val principal: String?,
    val supervisor: String, val supervisorNip: String?, val location: Location?,
)
/** Rekomendasi dari kunjungan sebelumnya. status = hasil cek pada visitasi ini. */
data class FollowUp(
    val answerId: String, val visitDate: String, val aspect: String,
    val recommendation: String, val previous: String, val status: String?,
)
data class Location(val latitude: Double, val longitude: Double, val accuracy: Double)
val FOLLOW_UP_STATUSES = listOf("belum", "proses", "selesai")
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

    /** Menutup database sebelum disalin atau diganti; akan terbuka lagi saat dipakai. */
    fun close() = helper.close()

    fun hasVisits(): Boolean = query("SELECT id FROM visitasi LIMIT 1") { 1 }.isNotEmpty()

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
                  (SELECT COUNT(*) FROM jawaban j WHERE j.visitasi_id = v.id AND j.skor IS NOT NULL),
                  v.status
           FROM visitasi v WHERE v.sekolah_id = ? AND v.deleted_at IS NULL
           ORDER BY v.tanggal DESC, v.updated_at DESC""",
        schoolId,
    ) { Visit(it.getString(0), it.getString(1), it.getString(2), it.getInt(3), it.getString(4) == "final") }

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

    fun visit(visitId: String): VisitDetail = query(
        """SELECT v.id, v.sekolah_id, v.tanggal, v.tahap, v.status, s.nama, s.npsn, s.kepsek_nama, p.nama, p.nip,
                  v.latitude, v.longitude, v.akurasi_m
           FROM visitasi v JOIN sekolah s ON s.id = v.sekolah_id
           JOIN pengawas p ON p.id = v.pengawas_id WHERE v.id = ?""",
        visitId,
    ) {
        VisitDetail(
            it.getString(0), it.getString(1), it.getString(2), it.getString(3),
            it.getString(4) == "final", it.getString(5), it.getString(6), it.getString(7),
            it.getString(8), it.getString(9),
            if (it.isNull(10)) null else Location(it.getDouble(10), it.getDouble(11), it.getDouble(12)),
        )
    }.first()

    /** Visitasi final tidak boleh diubah. */
    private fun requireDraft(visitId: String) = check(!visit(visitId).final) { "Visitasi sudah final" }

    private fun answerId(visitId: String, indicatorId: String): String? = query(
        "SELECT id FROM jawaban WHERE visitasi_id = ? AND indikator_id = ?", visitId, indicatorId,
    ) { it.getString(0) }.firstOrNull()

    fun photos(visitId: String, indicatorId: String): List<Photo> = query(
        """SELECT f.id, f.path_lokal FROM foto f JOIN jawaban j ON j.id = f.jawaban_id
           WHERE j.visitasi_id = ? AND j.indikator_id = ? AND f.deleted_at IS NULL
           ORDER BY f.diambil_at""",
        visitId, indicatorId,
    ) { Photo(it.getString(0), it.getString(1)) }

    fun addPhoto(visitId: String, indicatorId: String, path: String) {
        requireDraft(visitId)
        if (answerId(visitId, indicatorId) == null) saveAnswer(visitId, indicatorId, Answer())
        db.insertOrThrow("foto", null, ContentValues().apply {
            put("id", newId()); put("jawaban_id", answerId(visitId, indicatorId))
            put("path_lokal", path); put("diambil_at", now())
        })
    }

    fun deletePhoto(visitId: String, photoId: String) {
        requireDraft(visitId)
        db.update("foto", ContentValues().apply { put("deleted_at", now()) }, "id = ?", arrayOf(photoId))
    }

    fun signatures(visitId: String): List<Signature> = query(
        "SELECT peran, nama, path_lokal FROM tanda_tangan WHERE visitasi_id = ?", visitId,
    ) { Signature(it.getString(0), it.getString(1), it.getString(2)) }

    /** Menyimpan kedua tanda tangan dan mengunci visitasi dalam satu transaksi. */
    fun finalizeVisit(visitId: String, signatures: List<Signature>) {
        requireDraft(visitId)
        require(signatures.map { it.role }.toSet() == setOf("pengawas", "kepala_sekolah"))
        val database = db
        database.beginTransaction()
        try {
            signatures.forEach {
                database.insertOrThrow("tanda_tangan", null, ContentValues().apply {
                    put("id", newId()); put("visitasi_id", visitId); put("peran", it.role)
                    put("nama", it.name); put("path_lokal", it.path); put("ditandatangani_at", now())
                })
            }
            database.update(
                "visitasi", ContentValues().apply { put("status", "final"); put("updated_at", now()) },
                "id = ?", arrayOf(visitId),
            )
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    }

    fun recordReport(visitId: String, path: String) {
        val values = ContentValues().apply { put("path_lokal", path); put("dibuat_at", now()) }
        if (db.update("laporan", values, "visitasi_id = ?", arrayOf(visitId)) == 0) {
            values.put("id", newId()); values.put("visitasi_id", visitId)
            db.insertOrThrow("laporan", null, values)
        }
    }

    fun saveLocation(visitId: String, location: Location) {
        requireDraft(visitId)
        db.update("visitasi", ContentValues().apply {
            put("latitude", location.latitude); put("longitude", location.longitude)
            put("akurasi_m", location.accuracy); put("updated_at", now())
        }, "id = ?", arrayOf(visitId))
    }

    /**
     * Rekomendasi dari visitasi final lain di sekolah yang sama dan belum ditutup.
     * Untuk visitasi final, hanya yang dicek pada visitasi itu.
     */
    fun followUps(schoolId: String, visitId: String = ""): List<FollowUp> {
        val final = visitId.isNotEmpty() && visit(visitId).final
        val latest = """(SELECT t.status FROM tindak_lanjut t JOIN visitasi c ON c.id = t.visitasi_id
            WHERE t.jawaban_id = j.id AND c.status = 'final' AND c.id <> ?
            ORDER BY t.updated_at DESC LIMIT 1)"""
        val all = query(
            """SELECT j.id, v.tanggal, i.aspek, j.rekomendasi, COALESCE($latest, 'belum'),
                      (SELECT status FROM tindak_lanjut WHERE jawaban_id = j.id AND visitasi_id = ?)
               FROM jawaban j JOIN visitasi v ON v.id = j.visitasi_id
               JOIN indikator i ON i.id = j.indikator_id
               WHERE v.sekolah_id = ? AND v.id <> ? AND v.status = 'final' AND v.deleted_at IS NULL
                 AND TRIM(COALESCE(j.rekomendasi, '')) <> ''
               ORDER BY v.tanggal, i.urutan""",
            visitId, visitId, schoolId, visitId,
        ) {
            FollowUp(
                it.getString(0), it.getString(1), it.getString(2), it.getString(3),
                it.getString(4), it.getString(5),
            )
        }
        return if (final) all.filter { it.status != null }
        else all.filter { it.previous != "selesai" }
    }

    fun saveFollowUp(visitId: String, answerId: String, status: String) {
        requireDraft(visitId)
        val values = ContentValues().apply { put("status", status); put("updated_at", now()) }
        val changed = db.update(
            "tindak_lanjut", values, "visitasi_id = ? AND jawaban_id = ?", arrayOf(visitId, answerId),
        )
        if (changed == 0) {
            values.put("id", newId()); values.put("visitasi_id", visitId)
            values.put("jawaban_id", answerId)
            db.insertOrThrow("tindak_lanjut", null, values)
        }
    }

    fun saveAnswer(visitId: String, indicatorId: String, answer: Answer) {
        requireDraft(visitId)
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
