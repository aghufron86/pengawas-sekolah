-- Database MVP Aplikasi Pengawas Sekolah (SQLite)
-- id = UUID teks; waktu = epoch milidetik UTC
PRAGMA foreign_keys = ON;

CREATE TABLE pengawas (
  id TEXT PRIMARY KEY,
  nama TEXT NOT NULL,
  nip TEXT,
  email TEXT,
  updated_at INTEGER NOT NULL,
  synced_at INTEGER
);

CREATE TABLE sekolah (
  id TEXT PRIMARY KEY,
  npsn TEXT UNIQUE,
  nama TEXT NOT NULL,
  alamat TEXT,
  kepsek_nama TEXT,
  kepsek_nip TEXT,
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER,
  synced_at INTEGER
);

CREATE TABLE guru (
  id TEXT PRIMARY KEY,
  sekolah_id TEXT NOT NULL REFERENCES sekolah(id),
  nama TEXT NOT NULL,
  mapel TEXT,
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER,
  synced_at INTEGER
);

CREATE TABLE instrumen (
  id TEXT PRIMARY KEY,
  nama TEXT NOT NULL,
  versi TEXT NOT NULL,
  aktif INTEGER NOT NULL DEFAULT 1 CHECK (aktif IN (0,1)),
  UNIQUE (nama, versi)
);

CREATE TABLE indikator (
  id TEXT PRIMARY KEY,
  instrumen_id TEXT NOT NULL REFERENCES instrumen(id),
  urutan INTEGER NOT NULL,
  kelompok TEXT NOT NULL,
  komponen_butir TEXT NOT NULL,
  aspek TEXT NOT NULL,
  teks TEXT NOT NULL,
  UNIQUE (instrumen_id, urutan),
  UNIQUE (id, instrumen_id)
);

CREATE TABLE rubrik_skor (
  indikator_id TEXT NOT NULL REFERENCES indikator(id),
  skor INTEGER NOT NULL CHECK (skor BETWEEN 1 AND 4),
  deskripsi TEXT NOT NULL,
  PRIMARY KEY (indikator_id, skor)
);

CREATE TABLE visitasi (
  id TEXT PRIMARY KEY,
  sekolah_id TEXT NOT NULL REFERENCES sekolah(id),
  pengawas_id TEXT NOT NULL REFERENCES pengawas(id),
  instrumen_id TEXT NOT NULL REFERENCES instrumen(id),
  tahap TEXT NOT NULL CHECK (tahap IN ('memetakan','merencanakan','melaksanakan',
    'mengevaluasi','mengendalikan','meningkatkan','refleksi_akhir')),
  tanggal TEXT NOT NULL,
  latitude REAL,
  longitude REAL,
  akurasi_m REAL,
  status TEXT NOT NULL DEFAULT 'draf' CHECK (status IN ('draf','final')),
  updated_at INTEGER NOT NULL,
  deleted_at INTEGER,
  synced_at INTEGER,
  UNIQUE (id, instrumen_id)
);

CREATE TABLE jawaban (
  id TEXT PRIMARY KEY,
  visitasi_id TEXT NOT NULL,
  indikator_id TEXT NOT NULL,
  instrumen_id TEXT NOT NULL,
  skor INTEGER CHECK (skor BETWEEN 1 AND 4),
  catatan TEXT,
  rekomendasi TEXT,
  updated_at INTEGER NOT NULL,
  synced_at INTEGER,
  UNIQUE (visitasi_id, indikator_id),
  FOREIGN KEY (visitasi_id, instrumen_id) REFERENCES visitasi(id, instrumen_id),
  FOREIGN KEY (indikator_id, instrumen_id) REFERENCES indikator(id, instrumen_id)
);

-- Riwayat status RTL: satu baris setiap kali rekomendasi dicek
CREATE TABLE tindak_lanjut (
  id TEXT PRIMARY KEY,
  jawaban_id TEXT NOT NULL REFERENCES jawaban(id),
  visitasi_id TEXT NOT NULL REFERENCES visitasi(id),
  status TEXT NOT NULL CHECK (status IN ('belum','proses','selesai')),
  catatan TEXT,
  updated_at INTEGER NOT NULL,
  synced_at INTEGER,
  UNIQUE (jawaban_id, visitasi_id)
);

CREATE TABLE foto (
  id TEXT PRIMARY KEY,
  jawaban_id TEXT NOT NULL REFERENCES jawaban(id),
  path_lokal TEXT NOT NULL,
  keterangan TEXT,
  diambil_at INTEGER NOT NULL,
  drive_file_id TEXT,
  deleted_at INTEGER,
  synced_at INTEGER
);

CREATE TABLE tanda_tangan (
  id TEXT PRIMARY KEY,
  visitasi_id TEXT NOT NULL REFERENCES visitasi(id),
  peran TEXT NOT NULL CHECK (peran IN ('pengawas','kepala_sekolah')),
  nama TEXT NOT NULL,
  path_lokal TEXT NOT NULL,
  ditandatangani_at INTEGER NOT NULL,
  drive_file_id TEXT,
  synced_at INTEGER,
  UNIQUE (visitasi_id, peran)
);

CREATE TABLE laporan (
  id TEXT PRIMARY KEY,
  visitasi_id TEXT NOT NULL REFERENCES visitasi(id),
  path_lokal TEXT NOT NULL,
  dibuat_at INTEGER NOT NULL,
  drive_file_id TEXT,
  synced_at INTEGER
);

CREATE INDEX idx_visitasi_sekolah ON visitasi(sekolah_id, tanggal);
CREATE INDEX idx_guru_sekolah ON guru(sekolah_id);
CREATE INDEX idx_foto_jawaban ON foto(jawaban_id);

-- Rekomendasi yang belum selesai, per sekolah
CREATE VIEW rtl_terbuka AS
SELECT v.sekolah_id, j.id AS jawaban_id, i.aspek, j.rekomendasi,
       COALESCE((SELECT t.status FROM tindak_lanjut t WHERE t.jawaban_id = j.id
                 ORDER BY t.updated_at DESC LIMIT 1), 'belum') AS status
FROM jawaban j
JOIN visitasi v ON v.id = j.visitasi_id
JOIN indikator i ON i.id = j.indikator_id
WHERE v.status = 'final' AND v.deleted_at IS NULL
  AND TRIM(COALESCE(j.rekomendasi,'')) <> ''
  AND status <> 'selesai';
