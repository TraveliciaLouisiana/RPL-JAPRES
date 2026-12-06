package com.example.japres.dosen;

import com.example.japres.common.ApiException;
import com.example.japres.dosen.AturModels.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Halaman "Kelas & Pengawas":
 *  (1) konfirmasi kelas A / B yang benar-benar diajar: SEKALI per semester, lalu terkunci (hanya admin yang bisa mengubah)
 *      -> tabel konfirmasi_kelas
 *  (2) jadwal mengawas UTS / UAS: TIDAK diisi di form konfirmasi (jadwal ujian biasanya baru keluar belakangan);
 *      dosen memilihnya nanti di halaman mengawas.html, dan boleh diubah kapan saja -> tabel jadwal_pengawas_ujian (simpanAwas)
 */
@Service
public class AturService {

    private final JdbcTemplate jdbc;

    public AturService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static String jam(LocalTime t) {
        return String.format("%02d:%02d", t.getHour(), t.getMinute());
    }

    /** Semester aktif dosen = semester terbaru dari kelas yang diberikan kepadanya. */
    private String semester(String nid) {
        String s = jdbc.queryForObject("SELECT MAX(semester) FROM kelas WHERE nid = ?", String.class, nid);
        if (s == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Belum ada kelas yang diberikan kepada Anda semester ini.");
        }
        return s;
    }

    /**
     * Sudah konfirmasi? Dihitung PER SEMESTER (join ke kelas). Tabel konfirmasi_kelas tidak punya kolom semester,
     * jadi tanpa join ini konfirmasi semester lalu dianggap konfirmasi semester ini.
     */
    private boolean sudahKonfirmasi(String nid, String semester) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM konfirmasi_kelas c
                JOIN kelas k ON k.id_kelas = c.id_kelas
                WHERE c.nid = ? AND k.semester = ?
                """, Integer.class, nid, semester);
        return n != null && n > 0;
    }

    /** Dipakai endpoint /status (login & penjaga halaman). Dosen tanpa kelas dianggap belum konfirmasi, tidak melempar 404. */
    public boolean status(String nid) {
        String smt = jdbc.queryForObject("SELECT MAX(semester) FROM kelas WHERE nid = ?", String.class, nid);
        return smt != null && sudahKonfirmasi(nid, smt);
    }

    private List<KelasAtur> kelasDosen(String nid, String semester) {
        Set<String> sudah = new HashSet<>(jdbc.queryForList(
                "SELECT id_kelas FROM konfirmasi_kelas WHERE nid = ?", String.class, nid));
        return jdbc.query("""
                SELECT k.id_kelas, k.kode_mk, mk.nama_mk, mk.sks, k.nama_kelas
                FROM kelas k
                JOIN mata_kuliah mk ON mk.kode_mk = k.kode_mk
                WHERE k.nid = ? AND k.semester = ?
                ORDER BY k.kode_mk, k.nama_kelas
                """,
                (rs, i) -> new KelasAtur(rs.getString("id_kelas"), rs.getString("kode_mk"), rs.getString("nama_mk"),
                        rs.getInt("sks"), rs.getString("nama_kelas"), sudah.contains(rs.getString("id_kelas"))),
                nid, semester);
    }

    /** Sesi ujian mata kuliah LAIN (ujian mata kuliah sendiri tidak diawasi sendiri). Kelas A & B yang sama jam digabung. */
    private List<SesiUjian> sesiUjian(String nid, String semester) {
        return jdbc.query("""
                SELECT DISTINCT k.kode_mk, mk.nama_mk, ju.jenis_ujian, ju.tanggal_ujian, ju.jam_mulai, ju.jam_selesai
                FROM jadwal_ujian ju
                JOIN kelas k        ON k.id_kelas = ju.id_kelas
                JOIN mata_kuliah mk ON mk.kode_mk = k.kode_mk
                WHERE k.semester = ?
                  AND NOT EXISTS (SELECT 1 FROM kelas o
                                  WHERE o.kode_mk = k.kode_mk AND o.semester = k.semester AND o.nid = ?)
                ORDER BY ju.tanggal_ujian, ju.jam_mulai, k.kode_mk
                """,
                (rs, i) -> new SesiUjian(rs.getString("kode_mk") + "-" + rs.getString("jenis_ujian"),
                        rs.getString("jenis_ujian"),
                        rs.getObject("tanggal_ujian", LocalDate.class).toString(),
                        jam(rs.getObject("jam_mulai", LocalTime.class)),
                        jam(rs.getObject("jam_selesai", LocalTime.class)),
                        rs.getString("kode_mk"), rs.getString("nama_mk")),
                semester, nid);
    }

    /** Key sesi yang sekarang diawasi dosen: baris jadwal_pengawas_ujian yang tanggal & jamnya sama dengan sebuah sesi. */
    private List<String> awasDosen(String nid, List<SesiUjian> sesi) {
        List<String> hasil = new ArrayList<>();
        jdbc.query("SELECT tanggal, jam_mulai, jam_selesai FROM jadwal_pengawas_ujian WHERE nid = ?", rs -> {
            String tgl = rs.getObject("tanggal", LocalDate.class).toString();
            String mulai = jam(rs.getObject("jam_mulai", LocalTime.class));
            String selesai = jam(rs.getObject("jam_selesai", LocalTime.class));
            sesi.stream()
                    .filter(s -> s.tanggal().equals(tgl) && s.mulai().equals(mulai) && s.selesai().equals(selesai))
                    .findFirst()
                    .ifPresent(s -> { if (!hasil.contains(s.key())) hasil.add(s.key()); });
        }, nid);
        return hasil;
    }

    public DataAtur data(String nid) {
        String semester = semester(nid);
        List<SesiUjian> sesi = sesiUjian(nid, semester);
        return new DataAtur(semester, sudahKonfirmasi(nid, semester), kelasDosen(nid, semester), sesi,
                awasDosen(nid, sesi));
    }

    private static boolean bentrok(SesiUjian a, SesiUjian b) {
        return a.tanggal().equals(b.tanggal())
                && a.mulai().compareTo(b.selesai()) < 0 && b.mulai().compareTo(a.selesai()) < 0;
    }

    /**
     * Konfirmasi kelas: HANYA SEKALI per semester. Sesudah itu kelas tidak bisa diubah dosen
     * (perubahan dilakukan admin lewat data master).
     */
    @Transactional
    public void simpanKelas(String nid, List<String> idKelas) {
        // Dosen dikunci dulu supaya dua penyimpanan bersamaan bergantian (yang kedua akan melihat "sudah konfirmasi").
        jdbc.query("SELECT nid FROM dosen WHERE nid = ? FOR NO KEY UPDATE", rs -> { }, nid);

        String semester = semester(nid);
        if (sudahKonfirmasi(nid, semester)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Kelas sudah dikonfirmasi. Perubahan kelas hanya dapat dilakukan oleh admin.");
        }

        Set<String> kelasDipilih = new LinkedHashSet<>(idKelas == null ? List.of() : idKelas);
        if (kelasDipilih.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Pilih minimal satu kelas yang Anda ajar.");
        }
        Set<String> milikDosen = new HashSet<>();
        for (KelasAtur k : kelasDosen(nid, semester)) milikDosen.add(k.idKelas());
        if (!milikDosen.containsAll(kelasDipilih)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Ada kelas yang bukan diberikan kepada Anda.");
        }

        for (String id : kelasDipilih) {
            jdbc.update("INSERT INTO konfirmasi_kelas (nid, id_kelas) VALUES (?, ?)", nid, id);
        }
    }

    /** Jadwal mengawas UTS / UAS. Tidak menyentuh konfirmasi kelas. */
    @Transactional
    public void simpanAwas(String nid, List<String> keyAwas) {
        jdbc.query("SELECT nid FROM dosen WHERE nid = ? FOR NO KEY UPDATE", rs -> { }, nid);
        // Id pengawas (PW001, PW002, ...) dibuat dari nomor terbesar; kunci tabel agar dua dosen tidak mendapat id sama.
        jdbc.execute("LOCK TABLE jadwal_pengawas_ujian IN SHARE ROW EXCLUSIVE MODE");

        String semester = semester(nid);
        Set<String> awasDipilih = new LinkedHashSet<>(keyAwas == null ? List.of() : keyAwas);

        List<SesiUjian> semuaSesi = sesiUjian(nid, semester);
        List<SesiUjian> dipilih = new ArrayList<>();
        for (String key : awasDipilih) {
            SesiUjian s = semuaSesi.stream().filter(x -> x.key().equals(key)).findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Sesi ujian tidak dikenal: " + key));
            dipilih.add(s);
        }
        for (int i = 0; i < dipilih.size(); i++) {
            for (int j = i + 1; j < dipilih.size(); j++) {
                if (bentrok(dipilih.get(i), dipilih.get(j))) {
                    throw new ApiException(HttpStatus.CONFLICT, "Sesi mengawas bentrok: " + dipilih.get(i).jenis() + " "
                            + dipilih.get(i).nama() + " dengan " + dipilih.get(j).jenis() + " " + dipilih.get(j).nama() + ".");
                }
            }
        }
        // Jangan sampai mengawas di jam yang sudah dipakai untuk presentasi kelompok yang dijadwalkan dosen ini.
        for (SesiUjian s : dipilih) {
            Integer n = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM presentasi
                    WHERE nid = ? AND tanggal = ? AND jam_mulai < ? AND ? < jam_selesai
                    """, Integer.class, nid, LocalDate.parse(s.tanggal()), LocalTime.parse(s.selesai()), LocalTime.parse(s.mulai()));
            if (n != null && n > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "Bentrok dengan presentasi yang sudah Anda jadwalkan: "
                        + s.jenis() + " " + s.nama() + ".");
            }
        }

        // Hapus baris dosen ini yang cocok dengan sesi mana pun, lalu isi ulang sesuai pilihan.
        for (SesiUjian s : semuaSesi) {
            jdbc.update("DELETE FROM jadwal_pengawas_ujian WHERE nid = ? AND tanggal = ? AND jam_mulai = ? AND jam_selesai = ?",
                    nid, LocalDate.parse(s.tanggal()), LocalTime.parse(s.mulai()), LocalTime.parse(s.selesai()));
        }
        Integer maks = jdbc.queryForObject("""
                SELECT COALESCE(MAX(CAST(SUBSTRING(id_pengawas FROM 3) AS INTEGER)), 0)
                FROM jadwal_pengawas_ujian WHERE id_pengawas ~ '^PW[0-9]+$'
                """, Integer.class);
        int nomor = maks == null ? 0 : maks;
        Set<String> sudahDiisi = new HashSet<>();     // dua mata kuliah di jam yang sama cukup satu baris pengawas
        for (SesiUjian s : dipilih) {
            if (!sudahDiisi.add(s.tanggal() + s.mulai() + s.selesai())) continue;
            nomor++;
            jdbc.update("""
                    INSERT INTO jadwal_pengawas_ujian (id_pengawas, tanggal, jam_mulai, jam_selesai, nid)
                    VALUES (?, ?, ?, ?, ?)
                    """, String.format("PW%03d", nomor), LocalDate.parse(s.tanggal()),
                    LocalTime.parse(s.mulai()), LocalTime.parse(s.selesai()), nid);
        }
    }
}