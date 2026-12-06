-- JAPRES - admin.sql
-- how: jalanin sekali aja abis skema.sql, data.sql, dan tambahan.sql.

CREATE TABLE IF NOT EXISTS riwayat_import (
    id        SERIAL      PRIMARY KEY,
    jenis     VARCHAR(50) NOT NULL,
    status    VARCHAR(10) NOT NULL,
    berhasil  INT         NOT NULL DEFAULT 0,
    duplikat  INT         NOT NULL DEFAULT 0,
    waktu     TIMESTAMP   NOT NULL DEFAULT NOW()
);

INSERT INTO riwayat_import (jenis, status, berhasil, duplikat, waktu)
SELECT * FROM (VALUES
    ('Jadwal Kuliah',  'Berhasil', 24, 0, TIMESTAMP '2026-10-05 09:00'),
    ('Jadwal Ujian',   'Berhasil', 24, 0, TIMESTAMP '2026-10-03 09:00'),
    ('Data Mahasiswa', 'Berhasil', 30, 0, TIMESTAMP '2026-10-02 09:00'),
    ('Data Dosen',     'Berhasil',  6, 0, TIMESTAMP '2026-10-01 09:00')
) AS v(jenis, status, berhasil, duplikat, waktu)
WHERE NOT EXISTS (SELECT 1 FROM riwayat_import);