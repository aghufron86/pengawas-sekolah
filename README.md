# Aplikasi Pengawas Sekolah

Rencana aplikasi Android untuk membantu pengawas sekolah mencatat visitasi di lapangan, termasuk tanpa sinyal internet.

**Status:** versi awal. Aplikasi sudah bisa mencatat profil, sekolah, visitasi, dan 22 indikator, mengambil foto bukti, menerima tanda tangan di layar, dan membuat Berita Acara PDF (format sementara), memeriksa tindak lanjut kunjungan sebelumnya, merekam lokasi GPS, serta mencadangkan dan memulihkan data lewat Google Drive.

## Rencana fitur versi pertama

- Data sekolah binaan dan guru
- Pengisian instrumen (skor 1–4, catatan/temuan, rekomendasi)
- Foto bukti, tanda tangan di layar, koordinat GPS
- Pemantauan rencana tindak lanjut (Belum, Proses, Selesai)
- Berita Acara PDF
- Salinan data ke Google Drive milik pengawas sendiri

## Membangun aplikasi

Kode ada di folder `android/`. Buka dengan Android Studio, atau jalankan:

```bash
cd android && ./gradlew assembleDebug
```

GitHub Actions juga membuat APK:

- `pengawas-sekolah-apk-tetap`: dari `main`, ditandatangani kunci tetap, sehingga bisa diperbarui tanpa menghapus data.
- `pengawas-sekolah-apk-uji`: dengan kunci sementara, hanya untuk percobaan.

Kunci tetap dibaca dari secret `KEYSTORE_BASE64` dan `KEYSTORE_PASSWORD` (alias `pengawas`). Jika Anda membuat salinan repo ini, pakai kunci Anda sendiri.

## Cadangan Google Drive

Aplikasi hanya meminta izin `drive.file`, yaitu akses ke file buatannya sendiri. Di [Google Cloud Console](https://console.cloud.google.com):

1. Buat project, lalu aktifkan **Google Drive API**.
2. Di **Google Auth Platform**, isi informasi aplikasi dengan audiens **External**, lalu tambahkan akun penguji.
3. Di **Clients**, buat OAuth client jenis **Android** dengan package name `id.pengawas.sekolah` dan SHA-1 kunci tanda tangan APK (tercantum pada ringkasan build di GitHub Actions).

Tidak ada client ID atau kata sandi yang perlu dimasukkan ke dalam kode.

## Database

| File | Isi |
| --- | --- |
| `database/schema.sql` | 12 tabel SQLite dan tampilan `rtl_terbuka` |
| `database/seed.sql` | 22 indikator dari Instrumen Pemetaan Mutu Satuan Pendidikan 2025 |

Membuat database contoh:

```bash
cat database/schema.sql database/seed.sql | sqlite3 pengawas.db
```

Aktifkan `PRAGMA foreign_keys = ON;` pada setiap koneksi.

### Hubungan antar tabel

```mermaid
erDiagram
  sekolah ||--o{ guru : memiliki
  sekolah ||--o{ visitasi : dikunjungi
  pengawas ||--o{ visitasi : melakukan
  instrumen ||--o{ indikator : berisi
  instrumen ||--o{ visitasi : dipakai
  indikator ||--o{ rubrik_skor : dijelaskan
  indikator ||--o{ jawaban : dinilai
  visitasi ||--o{ jawaban : berisi
  jawaban ||--o{ foto : dibuktikan
  jawaban ||--o{ tindak_lanjut : dipantau
  visitasi ||--o{ tindak_lanjut : mengecek
  visitasi ||--o{ tanda_tangan : disahkan
  visitasi ||--o{ laporan : menghasilkan
```

## Yang belum pasti

- Rubrik arti skor 1–4 (tabel `rubrik_skor` masih kosong)
- Format resmi Berita Acara
- Jenis tanda tangan yang diterima dinas
- Apakah akun `belajar.id` mengizinkan akses aplikasi ke Drive

## Privasi

Jangan mengunggah data asli (nama, NIP, foto, hasil penilaian sekolah) ke repositori ini.

## Lisensi

[MIT](LICENSE). Isi instrumen di `database/seed.sql` berasal dari dokumen instrumen yang dipakai pengawas; hak atas teks aslinya tetap pada penyusunnya.
