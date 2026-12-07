package com.example.japres.portal;

import com.example.japres.portal.PortalModels.MataKuliah;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Database tiruan untuk pengujian white-box PortalService (tanpa PostgreSQL).
 *
 * - mataKuliah(...)          : daftar mata kuliah FRS mahasiswa (jawaban untuk jdbc.query + RowMapper).
 * - kelompok(id, tb)         : kelompok yang ada, beserta tugas besarnya.
 * - kelas(id, kodeMk)        : kelas yang ada, beserta mata kuliahnya.
 * - mkMahasiswa(npm, kodeMk) : isi tabel mahasiswa_mk.
 * - dikunci / sudahAnggota / jumlahAnggota / jumlahFrs / hasilDelete : jawaban query lainnya.
 * Setiap update() (INSERT / DELETE) dicatat, supaya tes bisa memeriksa apa saja yang disimpan.
 */
class FakePortalJdbc extends JdbcTemplate {

    private final List<MataKuliah> mataKuliah = new ArrayList<>();
    private final Map<String, String> tbKelompok = new HashMap<>();
    private final Map<String, String> mkKelas = new HashMap<>();
    private final Set<String> mahasiswaMk = new HashSet<>();

    boolean dikunci = false;
    int sudahAnggota = 0;
    int jumlahAnggota = 0;
    int jumlahFrs = 0;
    int hasilDelete = 1;

    final List<String> sqlUpdate = new ArrayList<>();
    final List<Object[]> argUpdate = new ArrayList<>();

    FakePortalJdbc mataKuliah(MataKuliah mk) {
        mataKuliah.add(mk);
        return this;
    }

    FakePortalJdbc kelompok(String idKelompok, String idTugasBesar) {
        tbKelompok.put(idKelompok, idTugasBesar);
        return this;
    }

    FakePortalJdbc kelas(String idKelas, String kodeMk) {
        mkKelas.put(idKelas, kodeMk);
        return this;
    }

    FakePortalJdbc mkMahasiswa(String npm, String kodeMk) {
        mahasiswaMk.add(npm + "|" + kodeMk);
        return this;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) {
        if (sql.contains("FROM frs_mengambil")) {
            return (List<T>) new ArrayList<>(mataKuliah);
        }
        throw new IllegalStateException("FakePortalJdbc tidak mengenali query: " + sql);
    }

    @Override
    public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
        Object hasil;
        if (sql.contains("SELECT dikunci FROM tugas_besar")) {
            hasil = dikunci;
        } else if (sql.contains("FROM anggota_kelompok WHERE id_kelompok = ? AND npm = ?")) {
            hasil = sudahAnggota;
        } else if (sql.contains("FROM anggota_kelompok WHERE id_kelompok = ?")) {
            hasil = jumlahAnggota;
        } else if (sql.contains("FROM frs_mengambil WHERE npm = ?")) {
            hasil = jumlahFrs;
        } else if (sql.contains("FROM mahasiswa_mk")) {
            hasil = mahasiswaMk.contains(args[0] + "|" + args[1]) ? 1 : 0;
        } else {
            throw new IllegalStateException("FakePortalJdbc tidak mengenali query: " + sql);
        }
        return requiredType.cast(hasil);
    }

    @Override
    public <T> List<T> queryForList(String sql, Class<T> elementType, Object... args) {
        String nilai;
        if (sql.contains("FROM kelompok WHERE id_kelompok = ?")) {
            nilai = tbKelompok.get(String.valueOf(args[0]));
        } else if (sql.contains("FROM kelas WHERE id_kelas = ?")) {
            nilai = mkKelas.get(String.valueOf(args[0]));
        } else {
            throw new IllegalStateException("FakePortalJdbc tidak mengenali query: " + sql);
        }
        return nilai == null ? List.of() : List.of(elementType.cast(nilai));
    }

    @Override
    public int update(String sql, Object... args) {
        String s = sql.strip();
        sqlUpdate.add(s);
        argUpdate.add(args);
        return s.startsWith("DELETE") ? hasilDelete : 1;
    }

    /** Argumen semua INSERT ke tabel tertentu, berurutan. */
    List<Object[]> insertKe(String tabel) {
        List<Object[]> hasil = new ArrayList<>();
        for (int i = 0; i < sqlUpdate.size(); i++) {
            if (sqlUpdate.get(i).startsWith("INSERT INTO " + tabel + " ")) hasil.add(argUpdate.get(i));
        }
        return hasil;
    }
}
