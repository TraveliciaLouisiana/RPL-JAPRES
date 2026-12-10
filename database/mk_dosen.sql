-- JAPRES - dosen_multi_mk.sql
-- Jalankan SEKALI pada database japres (setelah skema.sql, data.sql, tambahan.sql, admin.sql).
--
-- Tujuan: sebelumnya tiap dosen hanya mengajar 1 mata kuliah. Struktur tabel sebenarnya sudah mendukung
-- banyak mata kuliah per dosen (tabel kelas punya kolom nid per kelas), jadi yang diubah hanya DATA-nya.
--
-- Hasil:
--   NID001 (Haryanto)  : RPL kelas A & B  + Manajemen Proyek kelas A
--   NID002 (Maria)     : PBW kelas A & B  + Struktur Diskret kelas A
--   NID005             : Manajemen Proyek kelas B saja
--   NID006             : Struktur Diskret kelas B saja
-- Kelas yang dipindah sudah dicek: tidak bentrok dengan jadwal mengajar maupun jadwal mengawas dosen tujuan.

BEGIN;

UPDATE kelas SET nid = 'NID001' WHERE id_kelas = 'AIF233301-A';  -- Manajemen Proyek A
UPDATE kelas SET nid = 'NID002' WHERE id_kelas = 'AIF232105-A';  -- Struktur Diskret A

-- Konfirmasi kelas dihapus untuk dosen yang kelasnya berubah, supaya mereka melihat form
-- "Konfirmasi kelas" lagi dan memilih kelas dari semua mata kuliah yang kini diampu.
-- (Tanpa ini, kelas baru tidak muncul karena dosen dianggap sudah konfirmasi.)
DELETE FROM konfirmasi_kelas WHERE nid IN ('NID001', 'NID002', 'NID005', 'NID006');

COMMIT;
