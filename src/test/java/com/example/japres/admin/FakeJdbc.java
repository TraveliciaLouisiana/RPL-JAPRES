package com.example.japres.admin;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Database tiruan untuk pengujian white-box AdminService (tanpa PostgreSQL).
 *
 * - Data yang "sudah ada" disimpan sebagai himpunan nilai per "tabel.kolom",
 * mis. ada("mata_kuliah.kode_mk", "AIF233101").
 * Khusus mahasiswa_mk, nilainya "npm|kode_mk".
 * - queryForObject(COUNT ...) dan queryForList(...) dijawab dari data itu.
 * - Setiap update() (INSERT / DELETE) dicatat, supaya tes bisa memeriksa apa
 * saja yang disimpan.
 * - gagalJika(...) membuat update() yang SQL-nya memuat teks tertentu melempar
 * DataIntegrityViolationException
 * (meniru pelanggaran foreign key).
 */
class FakeJdbc extends JdbcTemplate {

    private static final Pattern HITUNG = Pattern.compile("FROM (\\w+) WHERE (\\w+) = \\?( AND (\\w+) = \\?)?");
    private static final Pattern DAFTAR = Pattern.compile("SELECT (\\w+) FROM (\\w+)");

    private final Map<String, Set<String>> isi = new HashMap<>();
    final List<String> sqlUpdate = new ArrayList<>();
    final List<Object[]> argUpdate = new ArrayList<>();
    final List<String> sqlDaftar = new ArrayList<>();
    int hasilDelete = 1;
    private String gagalJika;

    FakeJdbc ada(String tabelKolom, String... nilai) {
        isi.computeIfAbsent(tabelKolom, k -> new HashSet<>()).addAll(List.of(nilai));
        return this;
    }

    FakeJdbc gagalJika(String potonganSql) {
        this.gagalJika = potonganSql;
        return this;
    }

    @Override
    public <T> T queryForObject(String sql, Class<T> requiredType) {
        return queryForObject(sql, requiredType, new Object[0]);
    }

    @Override
    public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
        // COUNT(*) tanpa WHERE, dipakai sama ringkasan()
        Matcher mCount = Pattern.compile("SELECT COUNT\\(\\*\\) FROM (\\w+)\\s*$", Pattern.CASE_INSENSITIVE)
                .matcher(sql.trim());
        if (mCount.find()) {
            String tabel = mCount.group(1);
            // jumlah baris disimpen sebagai kunci khusus "__count__.<tabel>"
            String k = "__count__." + tabel;
            long n = isi.containsKey(k) ? Long.parseLong(isi.get(k).iterator().next()) : 0L;
            return requiredType.cast(n);
        }

        Matcher m = HITUNG.matcher(sql);
        if (!m.find()) {
            throw new IllegalStateException("FakeJdbc tidak mengenali query: " + sql);
        }
        boolean duaKolom = m.group(3) != null; // mahasiswa_mk: npm = ? AND kode_mk = ?
        String kunci = duaKolom ? m.group(1) : m.group(1) + "." + m.group(2);
        String nilai = duaKolom ? args[0] + "|" + args[1] : String.valueOf(args[0]);
        long n = isi.getOrDefault(kunci, Set.of()).contains(nilai) ? 1L : 0L;
        return requiredType.cast(n);
    }

    // set jumlah baris untuk hitung("tabel")
    FakeJdbc setCount(String tabel, long n) {
        isi.put("__count__." + tabel, new HashSet<>(Set.of(String.valueOf(n))));
        return this;
    }

    @Override
    public <T> List<T> queryForList(String sql, Class<T> elementType) {
        sqlDaftar.add(sql);
        Set<String> hasil;
        if (sql.contains("mahasiswa_mk")) {
            hasil = isi.getOrDefault("mahasiswa_mk", Set.of());
        } else {
            Matcher m = DAFTAR.matcher(sql);
            if (!m.find()) {
                throw new IllegalStateException("FakeJdbc tidak mengenali query: " + sql);
            }
            hasil = isi.getOrDefault(m.group(2) + "." + m.group(1), Set.of());
        }
        return new ArrayList<>(hasil).stream().map(elementType::cast).toList();
    }

    @Override
    public <T> List<T> query(String sql, org.springframework.jdbc.core.RowMapper<T> rowMapper, Object... args) {
        // buat test yang cuma butuh mastiin query kepanggil tanpa error.
        // kalau butuh data beneran, bisa di-extend nanti.
        return new ArrayList<>();
    }

    @Override
    public <T> List<T> query(String sql, org.springframework.jdbc.core.RowMapper<T> rowMapper) {
        return query(sql, rowMapper, new Object[0]);
    }

    @Override
    public int update(String sql, Object... args) {
        if (gagalJika != null && sql.contains(gagalJika)) {
            throw new DataIntegrityViolationException("pelanggaran foreign key (tiruan)");
        }
        sqlUpdate.add(sql);
        argUpdate.add(args);
        return sql.startsWith("DELETE") ? hasilDelete : 1;
    }

    /** Argumen semua INSERT ke tabel tertentu, berurutan. */
    List<Object[]> insertKe(String tabel) {
        List<Object[]> hasil = new ArrayList<>();
        for (int i = 0; i < sqlUpdate.size(); i++) {
            if (sqlUpdate.get(i).startsWith("INSERT INTO " + tabel + " ")) {
                hasil.add(argUpdate.get(i));
            }
        }
        return hasil;
    }
}