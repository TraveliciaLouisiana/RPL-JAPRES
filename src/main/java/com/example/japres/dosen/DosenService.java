package com.example.japres.dosen;

import com.example.japres.common.ApiException;
import com.example.japres.dosen.DosenModels.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DosenService {

    private final JdbcTemplate jdbc;

    public DosenService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // PROFIL

    public Profil profil(String nid) {
        List<Profil> hasil = jdbc.query("SELECT nid, nama, email FROM dosen WHERE nid = ?",
                (rs, i) -> new Profil(rs.getString("nid"), rs.getString("nama"), rs.getString("email")), nid);
        if (hasil.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Data dosen tidak ditemukan.");
        }
        return hasil.get(0);
    }

    // MATA KULIAH YANG DIAMPU

    private record BarisMk(String idTb, String kode, String nama, String semester,
                           String kelas, int kuota, int durasi, boolean dikunci) {}

    /** Tugas besar dari mata kuliah yang kelasnya diampu dosen ini (pada semester yang sama). */
    public List<MataKuliah> mataKuliah(String nid) {
        List<BarisMk> baris = jdbc.query("""
                SELECT tb.id_tugas_besar, mk.kode_mk, mk.nama_mk, tb.semester, k.nama_kelas,
                       tb.kuota, tb.durasi_presentasi, tb.dikunci
                FROM kelas k
                JOIN mata_kuliah mk ON mk.kode_mk = k.kode_mk
                JOIN tugas_besar tb ON tb.kode_mk = k.kode_mk AND tb.semester = k.semester
                WHERE k.nid = ?
                ORDER BY mk.kode_mk, k.nama_kelas
                """,
                (rs, i) -> new BarisMk(rs.getString("id_tugas_besar"), rs.getString("kode_mk"), rs.getString("nama_mk"),
                        rs.getString("semester"), rs.getString("nama_kelas"), rs.getInt("kuota"),
                        rs.getInt("durasi_presentasi"), rs.getBoolean("dikunci")),
                nid);

        // satu tugas besar bisa punya beberapa kelas yang diampu (mis. RPL kelas A dan B) -> digabung jadi satu
        Map<String, List<BarisMk>> perTb = baris.stream()
                .collect(Collectors.groupingBy(BarisMk::idTb, LinkedHashMap::new, Collectors.toList()));
        List<MataKuliah> hasil = new ArrayList<>();
        for (List<BarisMk> b : perTb.values()) {
            BarisMk x = b.get(0);
            hasil.add(new MataKuliah(x.idTb(), x.kode(), AturanKelompok.singkatan(x.nama()), x.nama(), x.semester(),
                    b.stream().map(BarisMk::kelas).toList(), x.kuota(), x.durasi(), x.dikunci()));
        }
        return hasil;
    }

    /** Hanya dosen pengampu yang boleh melihat / mengubah kelompok suatu tugas besar. */
    private MataKuliah mkDiampu(String nid, String idTugasBesar) {
        return mataKuliah(nid).stream().filter(m -> m.idTugasBesar().equals(idTugasBesar)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Anda bukan dosen pengampu mata kuliah ini."));
    }

    // KELOMPOK

    private record AnggotaRow(String idKelompok, Anggota anggota) {}
    private record PresentasiRow(String idKelompok, JadwalPresentasi jadwal) {}

    public DataKelompok kelompok(String nid, String idTugasBesar) {
        MataKuliah mk = mkDiampu(nid, idTugasBesar);

        List<String[]> daftar = jdbc.query(
                "SELECT id_kelompok, nama_kelompok FROM kelompok WHERE id_tugas_besar = ? ORDER BY id_kelompok",
                (rs, i) -> new String[]{rs.getString("id_kelompok"), rs.getString("nama_kelompok")}, idTugasBesar);

        // kelas anggota = kelas mata kuliah ini yang diambil mahasiswa di FRS (anggota satu kelompok bisa beda kelas)
        Map<String, List<Anggota>> anggota = jdbc.query("""
                SELECT ak.id_kelompok, m.npm, m.nama,
                       (SELECT k.nama_kelas FROM frs_mengambil f
                        JOIN kelas k ON k.id_kelas = f.id_kelas
                        WHERE f.npm = m.npm AND k.kode_mk = tb.kode_mk AND k.semester = tb.semester
                        LIMIT 1) AS kelas
                FROM anggota_kelompok ak
                JOIN kelompok kl    ON kl.id_kelompok = ak.id_kelompok
                JOIN tugas_besar tb ON tb.id_tugas_besar = kl.id_tugas_besar
                JOIN mahasiswa m    ON m.npm = ak.npm
                WHERE kl.id_tugas_besar = ?
                ORDER BY m.nama
                """,
                (rs, i) -> new AnggotaRow(rs.getString("id_kelompok"),
                        new Anggota(rs.getString("npm"), rs.getString("nama"), rs.getString("kelas"))),
                idTugasBesar).stream()
                .collect(Collectors.groupingBy(AnggotaRow::idKelompok, LinkedHashMap::new,
                        Collectors.mapping(AnggotaRow::anggota, Collectors.toList())));

        // Dosen selalu melihat jadwal presentasi, sudah dikunci atau belum
        Map<String, JadwalPresentasi> jadwal = jdbc.query("""
                SELECT p.id_kelompok, p.tanggal, p.jam_mulai, p.jam_selesai, p.ruangan
                FROM presentasi p
                JOIN kelompok kl ON kl.id_kelompok = p.id_kelompok
                WHERE kl.id_tugas_besar = ?
                """,
                (rs, i) -> new PresentasiRow(rs.getString("id_kelompok"), new JadwalPresentasi(
                        tanggal(rs.getObject("tanggal", LocalDate.class)),
                        jam(rs.getObject("jam_mulai", LocalTime.class)),
                        jam(rs.getObject("jam_selesai", LocalTime.class)),
                        rs.getString("ruangan"))),
                idTugasBesar).stream().collect(Collectors.toMap(PresentasiRow::idKelompok, PresentasiRow::jadwal));

        List<Kelompok> hasil = new ArrayList<>();
        for (String[] k : daftar) {
            hasil.add(new Kelompok(k[0], k[1].replaceFirst("(?i)^kelompok\\s*", ""), k[1],
                    anggota.getOrDefault(k[0], List.of()), jadwal.get(k[0])));
        }
        return new DataKelompok(idTugasBesar, mk.kuota(), cekDikunci(idTugasBesar), hasil);
    }

    /** Tombol "Tambah Kelompok": membuat satu kelompok kosong dengan nomor berikutnya. Mengembalikan id kelompok baru. */
    @Transactional
    public String tambahKelompok(String nid, String idTugasBesar) {
        MataKuliah mk = mkDiampu(nid, idTugasBesar);

        // FOR UPDATE: dua permintaan "Tambah" bersamaan tidak bisa menghasilkan id kelompok yang sama
        String tolak = AturanKelompok.cekTambah(kunciTugasBesar(idTugasBesar));
        if (tolak != null) {
            throw new ApiException(HttpStatus.CONFLICT, tolak);
        }

        List<String> idDiTb = jdbc.queryForList(
                "SELECT id_kelompok FROM kelompok WHERE id_tugas_besar = ? ORDER BY id_kelompok", String.class, idTugasBesar);
        List<String> namaDiTb = jdbc.queryForList(
                "SELECT nama_kelompok FROM kelompok WHERE id_tugas_besar = ?", String.class, idTugasBesar);
        // semua id yang sudah dipakai (termasuk tugas besar semester lain), supaya id baru tidak bentrok
        Set<String> idTerpakai = new HashSet<>(jdbc.queryForList("SELECT id_kelompok FROM kelompok", String.class));

        int nomor = AturanKelompok.nomorBaru(namaDiTb);
        String idBaru = AturanKelompok.idBaru(idDiTb, mk.nama(), nomor, idTerpakai);
        try {
            jdbc.update("INSERT INTO kelompok (id_kelompok, nama_kelompok, id_tugas_besar) VALUES (?, ?, ?)",
                    idBaru, "Kelompok " + nomor, idTugasBesar);
        } catch (DuplicateKeyException e) {
            // tugas besar lain baru saja memakai id yang sama di saat bersamaan
            throw new ApiException(HttpStatus.CONFLICT, "Kelompok baru saja ditambahkan oleh pengguna lain. Coba lagi.");
        }
        return idBaru;
    }

    /** Mengunci / membuka kunci kelompok. Setelah dikunci mahasiswa tidak bisa masuk, pindah, atau keluar kelompok. */
    @Transactional
    public void aturKunci(String nid, String idTugasBesar, boolean dikunci) {
        mkDiampu(nid, idTugasBesar);
        jdbc.update("UPDATE tugas_besar SET dikunci = ? WHERE id_tugas_besar = ?", dikunci, idTugasBesar);
    }

    // ------------------------------------------------------------------ HELPER

    private boolean cekDikunci(String idTugasBesar) {
        Boolean b = jdbc.queryForObject("SELECT dikunci FROM tugas_besar WHERE id_tugas_besar = ?", Boolean.class, idTugasBesar);
        return Boolean.TRUE.equals(b);
    }

    private boolean kunciTugasBesar(String idTugasBesar) {
        Boolean b = jdbc.queryForObject("SELECT dikunci FROM tugas_besar WHERE id_tugas_besar = ? FOR UPDATE", Boolean.class, idTugasBesar);
        return Boolean.TRUE.equals(b);
    }

    /** DD/MM/YYYY sesuai NFR. */
    private static String tanggal(LocalDate d) {
        return String.format("%02d/%02d/%04d", d.getDayOfMonth(), d.getMonthValue(), d.getYear());
    }

    private static String jam(LocalTime t) {
        return String.format("%02d:%02d", t.getHour(), t.getMinute());
    }
}
