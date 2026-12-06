-- admin.sql
-- jalanin sekali abis skema.sql, data.sql, dan tambahan.sql.

-- riwayat import, buat tabel "Riwayat Import" di dashboard
CREATE TABLE IF NOT EXISTS riwayat_import (
    id        SERIAL      PRIMARY KEY,
    jenis     VARCHAR(50) NOT NULL,
    status    VARCHAR(10) NOT NULL,
    berhasil  INT         NOT NULL DEFAULT 0,
    duplikat  INT         NOT NULL DEFAULT 0,
    waktu     TIMESTAMP   NOT NULL DEFAULT NOW()
);

-- isi awal biar dashboard nggak kosong. cuma jalan kalau tabelnya masih kosong.
INSERT INTO riwayat_import (jenis, status, berhasil, duplikat, waktu)
SELECT * FROM (VALUES
    ('Jadwal Kuliah',  'Berhasil', 24, 0, TIMESTAMP '2026-10-05 09:00'),
    ('Jadwal Ujian',   'Berhasil', 24, 0, TIMESTAMP '2026-10-03 09:00'),
    ('Data Mahasiswa', 'Berhasil', 30, 0, TIMESTAMP '2026-10-02 09:00'),
    ('Data Dosen',     'Berhasil',  6, 0, TIMESTAMP '2026-10-01 09:00')
) AS v(jenis, status, berhasil, duplikat, waktu)
WHERE NOT EXISTS (SELECT 1 FROM riwayat_import);

-- mata kuliah yang diambil tiap mahasiswa (diisi admin lewat impor).
-- mahasiswa nanti milih kelasnya sendiri di FRS, tapi cuma dari mata kuliah yang ada di sini.
CREATE TABLE IF NOT EXISTS mahasiswa_mk (
    npm      VARCHAR(10) NOT NULL REFERENCES mahasiswa(npm),
    kode_mk  VARCHAR(10) NOT NULL REFERENCES mata_kuliah(kode_mk),
    PRIMARY KEY (npm, kode_mk)
);

-- isi awal mahasiswa_mk dari FRS yang udah ada (data.sql), biar data lama tetap bisa dipakai.
-- mahasiswa baru nanti diisi lewat impor admin.
INSERT INTO mahasiswa_mk (npm, kode_mk)
SELECT DISTINCT f.npm, k.kode_mk
FROM frs_mengambil f
JOIN kelas k ON k.id_kelas = f.id_kelas
ON CONFLICT DO NOTHING;