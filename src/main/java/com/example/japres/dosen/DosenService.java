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
                  AND (EXISTS (SELECT 1 FROM konfirmasi_kelas c WHERE c.id_kelas = k.id_kelas)
                       OR NOT EXISTS (SELECT 1 FROM konfirmasi_kelas c
                                      JOIN kelas k2 ON k2.id_kelas = c.id_kelas
                                      WHERE c.nid = k.nid AND k2.semester = k.semester))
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
        return kelompok(nid, idTugasBesar, null);
    }

    /**
     * kelas = kelas yang dipilih di dropdown sidebar (mis. "A"); null = semua kelas.
     * Anggota satu kelompok bisa berasal dari kelas berbeda, jadi yang ditampilkan adalah kelompok yang punya
     * minimal satu anggota dari kelas itu, ditambah kelompok yang masih kosong (agar "Tambah Kelompok" tetap terlihat).
     */
    public DataKelompok kelompok(String nid, String idTugasBesar, String kelas) {
        MataKuliah mk = mkDiampu(nid, idTugasBesar);
        boolean perKelas = kelas != null && !kelas.isBlank();
        if (perKelas && !mk.kelas().contains(kelas)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Anda tidak mengampu kelas " + kelas + " pada mata kuliah ini.");
        }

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
            List<Anggota> isi = anggota.getOrDefault(k[0], List.of());
            if (perKelas && !isi.isEmpty() && isi.stream().noneMatch(a -> kelas.equals(a.kelas()))) continue;
            hasil.add(new Kelompok(k[0], k[1].replaceFirst("(?i)^kelompok\\s*", ""), k[1], isi, jadwal.get(k[0])));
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

    // MENGUBAH KELOMPOK (kuota, hapus kelompok, keluarkan / masukkan anggota)

    /** Kuota anggota per kelompok (sama untuk semua kelompok tugas besar ini). */
    @Transactional
    public void aturKuota(String nid, String idTugasBesar, int kuota) {
        mkDiampu(nid, idTugasBesar);
        kunciTugasBesar(idTugasBesar);                  // FOR UPDATE: tidak bisa bersamaan dengan mahasiswa yang sedang masuk kelompok
        Integer terbanyak = jdbc.queryForObject("""
                SELECT COALESCE(MAX(jumlah), 0) FROM (
                    SELECT COUNT(*) AS jumlah FROM anggota_kelompok ak
                    JOIN kelompok kl ON kl.id_kelompok = ak.id_kelompok
                    WHERE kl.id_tugas_besar = ?
                    GROUP BY ak.id_kelompok) t
                """, Integer.class, idTugasBesar);
        String tolak = AturanKelompok.cekKuota(kuota, terbanyak == null ? 0 : terbanyak);
        if (tolak != null) {
            throw new ApiException(kuota < AturanKelompok.KUOTA_MIN || kuota > AturanKelompok.KUOTA_MAKS
                    ? HttpStatus.BAD_REQUEST : HttpStatus.CONFLICT, tolak);
        }
        jdbc.update("UPDATE tugas_besar SET kuota = ? WHERE id_tugas_besar = ?", kuota, idTugasBesar);
    }

    /**
     * Menghapus kelompok beserta keanggotaannya dan jadwal presentasinya (mahasiswanya menjadi belum berkelompok).
     * Hanya selama kelompok belum dikunci.
     */
    @Transactional
    public void hapusKelompok(String nid, String idKelompok) {
        String tb = tugasBesarDariKelompok(idKelompok);
        mkDiampu(nid, tb);
        tolakBilaDikunci(tb);
        jdbc.update("DELETE FROM presentasi WHERE id_kelompok = ?", idKelompok);
        jdbc.update("DELETE FROM anggota_kelompok WHERE id_kelompok = ?", idKelompok);
        jdbc.update("DELETE FROM kelompok WHERE id_kelompok = ?", idKelompok);
    }

    /** Mengeluarkan satu mahasiswa dari kelompok (ia bisa memilih kelompok lain). Hanya selama belum dikunci. */
    @Transactional
    public void keluarkanAnggota(String nid, String idKelompok, String npm) {
        String tb = tugasBesarDariKelompok(idKelompok);
        mkDiampu(nid, tb);
        tolakBilaDikunci(tb);
        int n = jdbc.update("DELETE FROM anggota_kelompok WHERE id_kelompok = ? AND npm = ?", idKelompok, npm);
        if (n == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Mahasiswa tersebut bukan anggota kelompok ini.");
        }
    }

    /**
     * Memasukkan mahasiswa ke kelompok, atau memindahkannya bila ia sudah di kelompok lain pada tugas besar yang sama.
     * Aturan: lihat AturanKelompok.cekMasukkan (belum dikunci, mengambil mata kuliah ini, kuota belum penuh).
     */
    @Transactional
    public void masukkanAnggota(String nid, String idKelompok, String npm) {
        String tb = tugasBesarDariKelompok(idKelompok);
        MataKuliah mk = mkDiampu(nid, tb);
        boolean dikunci = kunciTugasBesar(tb);          // FOR UPDATE: kuota diperiksa bergantian dengan mahasiswa yang masuk sendiri

        Integer terdaftar = jdbc.queryForObject("""
                SELECT COUNT(*) FROM frs_mengambil f
                JOIN kelas k ON k.id_kelas = f.id_kelas
                WHERE f.npm = ? AND k.kode_mk = ? AND k.semester = ?
                """, Integer.class, npm, mk.kode(), mk.semester());
        Integer sudahDiSini = jdbc.queryForObject(
                "SELECT COUNT(*) FROM anggota_kelompok WHERE id_kelompok = ? AND npm = ?", Integer.class, idKelompok, npm);
        Integer jumlah = jdbc.queryForObject(
                "SELECT COUNT(*) FROM anggota_kelompok WHERE id_kelompok = ?", Integer.class, idKelompok);

        String tolak = AturanKelompok.cekMasukkan(dikunci, terdaftar != null && terdaftar > 0,
                sudahDiSini != null && sudahDiSini > 0, jumlah == null ? 0 : jumlah, mk.kuota());
        if (tolak != null) {
            throw new ApiException(HttpStatus.CONFLICT, tolak);
        }
        // satu mahasiswa hanya satu kelompok per tugas besar: keluarkan dari kelompok lamanya dulu
        jdbc.update("""
                DELETE FROM anggota_kelompok
                WHERE npm = ? AND id_kelompok IN (SELECT id_kelompok FROM kelompok WHERE id_tugas_besar = ?)
                """, npm, tb);
        jdbc.update("INSERT INTO anggota_kelompok (id_kelompok, npm) VALUES (?, ?)", idKelompok, npm);
    }

    /** Semua mahasiswa yang mengambil mata kuliah tugas besar ini (semester yang sama), beserta kelompoknya bila ada. */
    public List<Peserta> peserta(String nid, String idTugasBesar) {
        mkDiampu(nid, idTugasBesar);
        return jdbc.query("""
                SELECT m.npm, m.nama, k.nama_kelas, kl.id_kelompok, kl.nama_kelompok
                FROM tugas_besar tb
                JOIN kelas k          ON k.kode_mk = tb.kode_mk AND k.semester = tb.semester
                JOIN frs_mengambil f  ON f.id_kelas = k.id_kelas
                JOIN mahasiswa m      ON m.npm = f.npm
                LEFT JOIN anggota_kelompok ak ON ak.npm = m.npm
                      AND ak.id_kelompok IN (SELECT id_kelompok FROM kelompok WHERE id_tugas_besar = tb.id_tugas_besar)
                LEFT JOIN kelompok kl ON kl.id_kelompok = ak.id_kelompok
                WHERE tb.id_tugas_besar = ?
                ORDER BY k.nama_kelas, m.nama
                """,
                (rs, i) -> new Peserta(rs.getString("npm"), rs.getString("nama"), rs.getString("nama_kelas"),
                        rs.getString("id_kelompok"), rs.getString("nama_kelompok")),
                idTugasBesar);
    }

    private void tolakBilaDikunci(String idTugasBesar) {
        String tolak = AturanKelompok.cekUbah(kunciTugasBesar(idTugasBesar));
        if (tolak != null) {
            throw new ApiException(HttpStatus.CONFLICT, tolak);
        }
    }

    /** Mengunci / membuka kunci kelompok. Setelah dikunci mahasiswa tidak bisa masuk, pindah, atau keluar kelompok. */
    @Transactional
    public void aturKunci(String nid, String idTugasBesar, boolean dikunci) {
        mkDiampu(nid, idTugasBesar);
        jdbc.update("UPDATE tugas_besar SET dikunci = ? WHERE id_tugas_besar = ?", dikunci, idTugasBesar);
    }

    // JADWAL & PENJADWALAN

    /**
     * Data kalender satu minggu (Senin-Jumat) yang memuat {@code tanggalAcuan}:
     * jadwal mengajar Dosen, rentang sibuk untuk kelompok yang dipilih, dan presentasi kelompok tugas besar ini.
     * {@code idKelompok} boleh kosong: rentang sibuk hanya berisi jadwal Dosen dan presentasi lain.
     */
    public DataJadwal jadwal(String nid, String idTugasBesar, String idKelompok, LocalDate tanggalAcuan) {
        MataKuliah mk = mkDiampu(nid, idTugasBesar);
        String kel = (idKelompok == null || idKelompok.isBlank()) ? null : idKelompok;
        if (kel != null && !tugasBesarDariKelompok(kel).equals(idTugasBesar)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Kelompok tidak ditemukan pada mata kuliah ini.");
        }
        LocalDate senin = AturanJadwal.seninDari(tanggalAcuan);
        LocalDate jumat = senin.plusDays(4);

        List<String> tanggal = new ArrayList<>();
        for (int i = 0; i < 5; i++) tanggal.add(senin.plusDays(i).toString());

        List<KelasDosen> kelas = new ArrayList<>();
        jdbc.query("""
                SELECT jk.hari, jk.jam_mulai, jk.jam_selesai, jk.ruangan, mk.nama_mk, k.nama_kelas
                FROM kelas k
                JOIN jadwal_kuliah jk ON jk.id_kelas = k.id_kelas
                JOIN mata_kuliah mk   ON mk.kode_mk = k.kode_mk
                WHERE k.nid = ? AND k.semester = ?
                ORDER BY jk.jam_mulai
                """, rs -> {
            LocalDate tgl = tanggalHari(senin, rs.getString("hari"));
            if (tgl == null) return;
            kelas.add(new KelasDosen(tgl.toString(), AturanJadwal.namaHari(tgl),
                    jam(rs.getObject("jam_mulai", LocalTime.class)), jam(rs.getObject("jam_selesai", LocalTime.class)),
                    rs.getString("ruangan"), rs.getString("nama_mk"), rs.getString("nama_kelas")));
        }, nid, mk.semester());

        List<SlotSibuk> sibuk = sibuk(nid, idTugasBesar, mk.semester(), kel, senin, jumat).stream()
                .map(s -> new SlotSibuk(s.tanggal().toString(), jam(s.mulai()), jam(s.selesai()), s.alasan()))
                .toList();

        List<SlotPresentasi> presentasi = jdbc.query("""
                SELECT p.id_kelompok, kl.nama_kelompok, p.tanggal, p.jam_mulai, p.jam_selesai, p.ruangan
                FROM presentasi p
                JOIN kelompok kl ON kl.id_kelompok = p.id_kelompok
                WHERE kl.id_tugas_besar = ? AND p.tanggal BETWEEN ? AND ?
                ORDER BY p.tanggal, p.jam_mulai
                """,
                (rs, i) -> {
                    LocalDate tgl = rs.getObject("tanggal", LocalDate.class);
                    return new SlotPresentasi(rs.getString("id_kelompok"),
                            rs.getString("nama_kelompok").replaceFirst("(?i)^kelompok\\s*", ""),
                            tgl.toString(), AturanJadwal.namaHari(tgl),
                            jam(rs.getObject("jam_mulai", LocalTime.class)), jam(rs.getObject("jam_selesai", LocalTime.class)),
                            rs.getString("ruangan"));
                },
                idTugasBesar, senin, jumat);

        return new DataJadwal(idTugasBesar, mk.durasi(), senin.toString(), tanggal, kelas, sibuk, presentasi,
                jumlahPresentasi(idTugasBesar));
    }

    /** Jumlah jadwal presentasi di tugas besar ini (semua kelas); dipakai tombol "Hapus Semua Jadwal". */
    private int jumlahPresentasi(String idTugasBesar) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM presentasi p
                JOIN kelompok kl ON kl.id_kelompok = p.id_kelompok
                WHERE kl.id_tugas_besar = ?
                """, Integer.class, idTugasBesar);
        return n == null ? 0 : n;
    }

    /**
     * Mengatur durasi presentasi (menit) untuk SEMUA kelompok pada tugas besar ini.
     * Jam selesai presentasi yang sudah tersimpan dihitung dari durasi lama, jadi perubahan ditolak (409)
     * selama masih ada kelompok yang sudah dijadwalkan; hapus dulu lewat "Remove Slot".
     */
    @Transactional
    public void aturDurasi(String nid, String idTugasBesar, int menit) {
        MataKuliah mk = mkDiampu(nid, idTugasBesar);
        String tolak = AturanJadwal.cekDurasi(menit);
        if (tolak != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, tolak);
        }
        if (menit == mk.durasi()) {
            return;                                     // tidak ada yang berubah
        }

        kunciTugasBesar(idTugasBesar);                  // FOR UPDATE: bergantian dengan simpanPresentasi
        Integer terjadwal = jdbc.queryForObject("""
                SELECT COUNT(*) FROM presentasi p
                JOIN kelompok kl ON kl.id_kelompok = p.id_kelompok
                WHERE kl.id_tugas_besar = ?
                """, Integer.class, idTugasBesar);
        if (terjadwal != null && terjadwal > 0) {
            throw new ApiException(HttpStatus.CONFLICT, terjadwal + " kelompok sudah punya jadwal presentasi dengan durasi "
                    + mk.durasi() + " menit. Hapus jadwal tersebut dulu (Remove Slot) sebelum mengubah durasi.");
        }
        jdbc.update("UPDATE tugas_besar SET durasi_presentasi = ? WHERE id_tugas_besar = ?", menit, idTugasBesar);
    }

    /**
     * Tombol "Tetapkan Jadwal Presentasi" (juga dipakai "Edit Slot"). Jam selesai dihitung server
     * dari durasi tugas besar. Slot diperiksa ulang terhadap semua jadwal sibuk; bila bentrok ditolak (409).
     * Kelompok yang sudah punya jadwal: barisnya diperbarui (id_presentasi tetap), bukan dibuat baru.
     */
    @Transactional
    public JadwalPresentasi simpanPresentasi(String nid, String idKelompok, String tanggalTeks, String mulaiTeks, String ruangan) {
        String tb = tugasBesarDariKelompok(idKelompok);
        MataKuliah mk = mkDiampu(nid, tb);              // pengampu dicek dari tugas besar milik kelompok, bukan dari input
        kunciTugasBesar(tb);                            // FOR UPDATE: dua penetapan bersamaan diperiksa bergantian
        // Kunci juga baris Dosen dan setiap anggota kelompok: penetapan di mata kuliah LAIN yang melibatkan
        // Dosen atau mahasiswa yang sama harus menunggu transaksi ini selesai, supaya pemeriksaan bentrok di bawah
        // tidak terlewat (jadwal ganda). Urutan selalu tugas_besar -> dosen -> mahasiswa (urut NPM) agar tidak deadlock.
        // FOR NO KEY UPDATE tidak menghalangi INSERT lain yang hanya mereferensikan baris ini (foreign key).
        jdbc.query("SELECT nid FROM dosen WHERE nid = ? FOR NO KEY UPDATE", rs -> { }, nid);
        jdbc.query("""
                SELECT npm FROM mahasiswa
                WHERE npm IN (SELECT npm FROM anggota_kelompok WHERE id_kelompok = ?)
                ORDER BY npm
                FOR NO KEY UPDATE
                """, rs -> { }, idKelompok);

        LocalDate tanggal;
        LocalTime mulai;
        try {
            tanggal = LocalDate.parse(tanggalTeks);
            mulai = LocalTime.parse(mulaiTeks);
        } catch (RuntimeException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Format tanggal atau jam tidak valid.");
        }
        LocalTime selesai = mulai.plusMinutes(mk.durasi());

        List<String> alasan = AturanJadwal.cekSlot(tanggal, mulai, selesai, ruangan,
                sibuk(nid, tb, mk.semester(), idKelompok, tanggal, tanggal));
        if (!alasan.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, String.join(" ", alasan));
        }

        String r = ruangan.trim();
        List<String> ada = jdbc.queryForList("SELECT id_presentasi FROM presentasi WHERE id_kelompok = ?", String.class, idKelompok);
        try {
            if (ada.isEmpty()) {
                jdbc.update("""
                        INSERT INTO presentasi (id_presentasi, tanggal, jam_mulai, jam_selesai, ruangan, id_kelompok, nid)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """, idPresentasiBaru(), tanggal, mulai, selesai, r, idKelompok, nid);
            } else {
                jdbc.update("""
                        UPDATE presentasi SET tanggal = ?, jam_mulai = ?, jam_selesai = ?, ruangan = ?, nid = ?
                        WHERE id_presentasi = ?
                        """, tanggal, mulai, selesai, r, nid, ada.get(0));
            }
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "Jadwal baru saja diubah oleh pengguna lain. Muat ulang halaman lalu coba lagi.");
        }
        return new JadwalPresentasi(tanggal(tanggal), jam(mulai), jam(selesai), r);
    }

    /**
     * Tombol "Hapus Semua Jadwal": menghapus jadwal presentasi SEMUA kelompok tugas besar ini (semua kelas).
     * Mengembalikan jumlah jadwal yang dihapus; 404 bila memang belum ada jadwal.
     */
    @Transactional
    public int hapusSemuaPresentasi(String nid, String idTugasBesar) {
        mkDiampu(nid, idTugasBesar);
        kunciTugasBesar(idTugasBesar);                  // FOR UPDATE: tidak bersamaan dengan penetapan jadwal baru
        int n = jdbc.update("""
                DELETE FROM presentasi
                WHERE id_kelompok IN (SELECT id_kelompok FROM kelompok WHERE id_tugas_besar = ?)
                """, idTugasBesar);
        if (n == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Belum ada jadwal presentasi untuk dihapus.");
        }
        return n;
    }

    /** Tombol "Remove Slot": menghapus jadwal presentasi satu kelompok. */
    @Transactional
    public void hapusPresentasi(String nid, String idKelompok) {
        mkDiampu(nid, tugasBesarDariKelompok(idKelompok));
        int n = jdbc.update("DELETE FROM presentasi WHERE id_kelompok = ?", idKelompok);
        if (n == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Kelompok ini belum memiliki jadwal presentasi.");
        }
    }

    /**
     * Semua rentang waktu ketika presentasi kelompok {@code idKelompok} TIDAK boleh dijadwalkan, antara {@code dari} dan {@code sampai}:
     *  - jadwal mengajar Dosen (mata kuliah LAIN) dan jadwal mengawas ujian Dosen,
     *  - kuliah (mata kuliah LAIN) dan ujian setiap anggota kelompok,
     *  - presentasi lain: kelompok lain di tugas besar yang sama, presentasi lain Dosen ini,
     *    dan presentasi anggota kelompok di mata kuliah lain.
     * Jam kuliah mata kuliah tugas besar ini sendiri BOLEH dipakai presentasi (presentasi menggantikan sesi kuliah),
     * jadi kelas mata kuliah itu tidak dihitung, baik untuk Dosen maupun anggota kelompok.
     * Presentasi kelompok itu sendiri tidak dihitung (supaya "Edit Slot" bisa memindahkannya).
     * Jadwal kuliah (per hari) hanya diambil dari kelas pada {@code semester} tugas besar ini,
     * supaya kelas semester lalu tidak ikut menghalangi.
     */
    private List<AturanJadwal.Sibuk> sibuk(String nid, String idTugasBesar, String semester, String idKelompok,
                                           LocalDate dari, LocalDate sampai) {
        List<AturanJadwal.Sibuk> hasil = new ArrayList<>();
        String kel = idKelompok == null ? "" : idKelompok;

        // jadwal mengajar Dosen (per hari dalam seminggu)
        jdbc.query("""
                SELECT jk.hari, jk.jam_mulai, jk.jam_selesai, mk.nama_mk, k.nama_kelas
                FROM kelas k
                JOIN jadwal_kuliah jk ON jk.id_kelas = k.id_kelas
                JOIN mata_kuliah mk   ON mk.kode_mk = k.kode_mk
                WHERE k.nid = ? AND k.semester = ?
                  AND k.kode_mk <> (SELECT kode_mk FROM tugas_besar WHERE id_tugas_besar = ?)
                """, rs -> {
            tambahMingguan(hasil, dari, sampai, rs.getString("hari"),
                    rs.getObject("jam_mulai", LocalTime.class), rs.getObject("jam_selesai", LocalTime.class),
                    "jadwal mengajar Anda (" + rs.getString("nama_mk") + " kelas " + rs.getString("nama_kelas") + ")");
        }, nid, semester, idTugasBesar);

        // jadwal mengawas ujian Dosen
        jdbc.query("""
                SELECT tanggal, jam_mulai, jam_selesai FROM jadwal_pengawas_ujian
                WHERE nid = ? AND tanggal BETWEEN ? AND ?
                """, rs -> {
            hasil.add(new AturanJadwal.Sibuk(rs.getObject("tanggal", LocalDate.class),
                    rs.getObject("jam_mulai", LocalTime.class), rs.getObject("jam_selesai", LocalTime.class),
                    "jadwal mengawas ujian Anda"));
        }, nid, dari, sampai);

        // kuliah setiap anggota kelompok (per hari dalam seminggu)
        jdbc.query("""
                SELECT jk.hari, jk.jam_mulai, jk.jam_selesai, mk.nama_mk, m.nama
                FROM anggota_kelompok ak
                JOIN mahasiswa m      ON m.npm = ak.npm
                JOIN frs_mengambil f  ON f.npm = ak.npm
                JOIN kelas k          ON k.id_kelas = f.id_kelas
                JOIN jadwal_kuliah jk ON jk.id_kelas = k.id_kelas
                JOIN mata_kuliah mk   ON mk.kode_mk = k.kode_mk
                WHERE ak.id_kelompok = ? AND k.semester = ?
                  AND k.kode_mk <> (SELECT kode_mk FROM tugas_besar WHERE id_tugas_besar = ?)
                """, rs -> {
            tambahMingguan(hasil, dari, sampai, rs.getString("hari"),
                    rs.getObject("jam_mulai", LocalTime.class), rs.getObject("jam_selesai", LocalTime.class),
                    "kuliah " + rs.getString("nama") + " (" + rs.getString("nama_mk") + ")");
        }, kel, semester, idTugasBesar);

        // ujian setiap anggota kelompok
        jdbc.query("""
                SELECT ju.tanggal_ujian, ju.jam_mulai, ju.jam_selesai, ju.jenis_ujian, mk.nama_mk, m.nama
                FROM anggota_kelompok ak
                JOIN mahasiswa m     ON m.npm = ak.npm
                JOIN frs_mengambil f ON f.npm = ak.npm
                JOIN kelas k         ON k.id_kelas = f.id_kelas
                JOIN jadwal_ujian ju ON ju.id_kelas = k.id_kelas
                JOIN mata_kuliah mk  ON mk.kode_mk = k.kode_mk
                WHERE ak.id_kelompok = ? AND ju.tanggal_ujian BETWEEN ? AND ?
                """, rs -> {
            hasil.add(new AturanJadwal.Sibuk(rs.getObject("tanggal_ujian", LocalDate.class),
                    rs.getObject("jam_mulai", LocalTime.class), rs.getObject("jam_selesai", LocalTime.class),
                    rs.getString("jenis_ujian") + " " + rs.getString("nama_mk") + " (" + rs.getString("nama") + ")"));
        }, kel, dari, sampai);

        // presentasi lain yang tidak boleh bersamaan
        jdbc.query("""
                SELECT p.tanggal, p.jam_mulai, p.jam_selesai, kl.nama_kelompok, mk.nama_mk
                FROM presentasi p
                JOIN kelompok kl    ON kl.id_kelompok = p.id_kelompok
                JOIN tugas_besar tb ON tb.id_tugas_besar = kl.id_tugas_besar
                JOIN mata_kuliah mk ON mk.kode_mk = tb.kode_mk
                WHERE p.tanggal BETWEEN ? AND ?
                  AND p.id_kelompok <> ?
                  AND (kl.id_tugas_besar = ?
                       OR p.nid = ?
                       OR p.id_kelompok IN (SELECT ak2.id_kelompok FROM anggota_kelompok ak2
                                            WHERE ak2.npm IN (SELECT npm FROM anggota_kelompok WHERE id_kelompok = ?)))
                """, rs -> {
            hasil.add(new AturanJadwal.Sibuk(rs.getObject("tanggal", LocalDate.class),
                    rs.getObject("jam_mulai", LocalTime.class), rs.getObject("jam_selesai", LocalTime.class),
                    "presentasi " + rs.getString("nama_kelompok") + " " + rs.getString("nama_mk")));
        }, dari, sampai, kel, idTugasBesar, nid, kel);

        return hasil;
    }

    /** Jadwal mingguan (kolom hari) dimasukkan ke setiap tanggal yang harinya sama dalam rentang [dari, sampai]. */
    private static void tambahMingguan(List<AturanJadwal.Sibuk> hasil, LocalDate dari, LocalDate sampai,
                                       String hari, LocalTime mulai, LocalTime selesai, String alasan) {
        for (LocalDate d = dari; !d.isAfter(sampai); d = d.plusDays(1)) {
            if (AturanJadwal.namaHari(d).equalsIgnoreCase(hari == null ? "" : hari.trim())) {
                hasil.add(new AturanJadwal.Sibuk(d, mulai, selesai, alasan));
            }
        }
    }

    /** Tanggal untuk nama hari pada minggu {@code senin}, atau null bila nama harinya tidak dikenali. */
    private static LocalDate tanggalHari(LocalDate senin, String hari) {
        try {
            return AturanJadwal.tanggalDiMinggu(senin, hari);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** PR001, PR002, ... nomor berikutnya setelah nomor terbesar yang sudah ada. */
    private String idPresentasiBaru() {
        Integer maks = jdbc.queryForObject("""
                SELECT COALESCE(MAX(CAST(SUBSTRING(id_presentasi FROM 3) AS INTEGER)), 0)
                FROM presentasi WHERE id_presentasi ~ '^PR[0-9]+$'
                """, Integer.class);
        return String.format("PR%03d", (maks == null ? 0 : maks) + 1);
    }

    // ------------------------------------------------------------------ HELPER

    private String tugasBesarDariKelompok(String idKelompok) {
        List<String> tb = jdbc.queryForList("SELECT id_tugas_besar FROM kelompok WHERE id_kelompok = ?", String.class, idKelompok);
        if (tb.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Kelompok tidak ditemukan.");
        }
        return tb.get(0);
    }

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