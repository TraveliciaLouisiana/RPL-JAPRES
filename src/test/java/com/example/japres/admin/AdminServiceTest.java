package com.example.japres.admin;

import com.example.japres.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pengujian WHITE-BOX untuk AdminService: validasi (lewat tambah), cekJam, tambah, dan hapus.
 * Tanpa Spring / PostgreSQL: database diganti FakeJdbc.
 *   ./gradlew test --tests "com.example.japres.admin.*"
 *
 * Setiap kondisi dari keputusan majemuk dihitung sendiri. Keputusan per metode:
 *
 * validasi(jenis, baris), bagian bersama:  C1 for: masih ada kolom?  C2 kolom kosong?  + switch 6 jenis (5 keputusan).
 *   Graf alir dipecah per jenis supaya terbaca:
 *   MAHASISWA    : M1 NPM bukan 10 digit?  M2 email tidak valid?  M3 email bukan NPM@?  M4 kode_mk tidak ada?  V(G) = 5  (MV1..MV5)
 *   DOSEN        : D1 NID bukan huruf/angka?  D2 email tidak valid?                              V(G) = 3  (DV1..DV3)
 *   M2 / D2 = cekDomainEmail, keputusan majemuk: E1 format email salah?  E2 domain bukan domain kampus?
 *     (mahasiswa @student.unpar.ac.id, dosen @unpar.ac.id). Tiap kondisi diuji sendiri (MV2a/MV2b, DV2a/DV2b).
 *   MATA_KULIAH  : S1 sks < 1?  S2 sks > 9?                                                       V(G) = 3  (SV1..SV3)
 *   KELAS        : K1 nama_kelas bukan 1 huruf kapital?  K2 kode_mk tidak ada?  K3 NID tidak ada? V(G) = 4  (KV1..KV4)
 *   JADWAL_KULIAH: H1 hari bukan Senin-Jumat?  H2 kelas tidak ada?  lalu cekJam                   V(G) = 3  (HV1..HV3)
 *   JADWAL_UJIAN : U1 bukan UTS/UAS?  U2 tanggal bukan DD/MM/YYYY?  U3 kelas tidak ada? lalu cekJam V(G) = 4 (UV1..UV4)
 *
 * cekJam(mulai, selesai): J1 format mulai salah?  J2 format selesai salah?  J3 selesai tidak setelah mulai?
 *   V(G) = 3 + 1 = 4 (CJ1..CJ4)
 *
 * tambah(jenis, isian, admin): T1 ada error validasi?  T2 data sudah ada?  T3 jenis MAHASISWA?
 *   T4 profil mahasiswa sudah ada?  T5 for: masih ada perintah SQL?  T6 DataIntegrityViolation?
 *   (+ T7 email sudah dipakai akun lain? -> 409; dilewati bila profil mahasiswa sudah ada, lihat TB7)
 *   V(G) = 6 + 1 = 7 (TB1..TB6). Jalur "T5 tanpa iterasi" tidak mungkin dilalui (siapkan() selalu
 *   menghasilkan minimal 1 perintah), sehingga basis yang bisa dieksekusi berisi 6 jalur.
 *
 * hapus(jenis, kunci): H1 jenis MAHASISWA?  H2 tidak ada baris terhapus?  H3 DataIntegrityViolation?
 *   V(G) = 3 + 1 = 4 (HP1..HP4)
 *
 * Batasan: @Transactional (rollback) tidak aktif di unit test tanpa Spring. Untuk cabang
 * DataIntegrityViolation yang diuji adalah ApiException yang dilempar; rollback-nya urusan Spring
 * dan diuji di pengujian black-box / integrasi.
 */
class AdminServiceTest {

    private FakeJdbc db;
    private AdminService service;

    @BeforeEach
    void siapkan() {
        db = new FakeJdbc()
                .ada("mata_kuliah.kode_mk", "AIF233101")
                .ada("dosen.nid", "NID001")
                .ada("kelas.id_kelas", "AIF233101-A");
        service = new AdminService(db);
    }

    /** baris("npm", "6182401999", "nama", "Budi") -> map kolom -> nilai */
    private static Map<String, String> baris(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    private void ditolak(JenisData jenis, Map<String, String> isian, int status, String pesan) {
        ApiException e = assertThrows(ApiException.class, () -> service.tambah(jenis, isian, "ADM001"));
        assertEquals(status, e.getStatus().value());
        assertEquals(pesan, e.getMessage());
        assertTrue(db.sqlUpdate.isEmpty(), "tidak boleh ada data yang disimpan");
    }

    private static Map<String, String> mhs(String npm, String email, String kodeMk) {
        return baris("npm", npm, "nama", "Budi Santoso", "email", email, "kode_mk", kodeMk);
    }

    private static Map<String, String> kuliah(String hari, String mulai, String selesai, String idKelas) {
        return baris("id_jadwal_kuliah", "JK901", "hari", hari, "ruangan", "9018",
                "jam_mulai", mulai, "jam_selesai", selesai, "id_kelas", idKelas);
    }

    private static Map<String, String> ujian(String jenis, String tanggal, String mulai, String selesai, String idKelas) {
        return baris("id_jadwal_ujian", "JU901", "jenis_ujian", jenis, "tanggal_ujian", tanggal,
                "jam_mulai", mulai, "jam_selesai", selesai, "id_kelas", idKelas);
    }

    // ================================================================ validasi: bagian bersama

    @Test // C2 benar: kolom kosong (spasi saja juga dianggap kosong karena di-trim)
    void validasi_kolomKosong_ditolak() {
        ditolak(JenisData.DOSEN, baris("nid", "NID777", "nama", "   ", "email", "x@unpar.ac.id"),
                400, "kolom nama nggak boleh kosong.");
    }

    @Test // C2 benar: kolom tidak dikirim sama sekali diperlakukan sebagai kosong
    void validasi_kolomHilang_ditolak() {
        ditolak(JenisData.DOSEN, baris("nid", "NID777", "nama", "Andi"), 400, "kolom email nggak boleh kosong.");
    }

    // ================================================================ validasi: MAHASISWA (V(G) = 4)

    @Test // MV1: M1 benar -> NPM 9 digit (nilai batas: 10 digit boleh, lihat MV5)
    void mahasiswa_npmBukan10Digit_ditolak() {
        ditolak(JenisData.MAHASISWA, mhs("618240199", "budi@student.unpar.ac.id", "AIF233101"),
                400, "NPM 618240199 harus 10 digit angka.");
    }

    @Test // MV2a: M2 benar lewat E1 -> format email salah (tanpa titik setelah @)
    void mahasiswa_emailTidakValid_ditolak() {
        ditolak(JenisData.MAHASISWA, mhs("6182401999", "budi@unpar", "AIF233101"),
                400, "email budi@unpar harus pakai domain @student.unpar.ac.id.");
    }

    @Test // MV2b: M2 benar lewat E2 -> format benar, tapi domain dosen (@unpar.ac.id) dipakai mahasiswa
    void mahasiswa_emailDomainDosen_ditolak() {
        ditolak(JenisData.MAHASISWA, mhs("6182401999", "budi@unpar.ac.id", "AIF233101"),
                400, "email budi@unpar.ac.id harus pakai domain @student.unpar.ac.id.");
    }

    @Test // MV3: M3 benar -> domain benar, tapi bagian sebelum @ bukan NPM mahasiswa itu
    void mahasiswa_emailBukanNpm_ditolak() {
        ditolak(JenisData.MAHASISWA, mhs("6182401999", "budi@student.unpar.ac.id", "AIF233101"),
                400, "email harus NPM@student.unpar.ac.id (contoh 6182401060@student.unpar.ac.id) ATAU NPM belum valid");
    }

    @Test // MV4: M4 benar -> mata kuliah belum diimpor
    void mahasiswa_kodeMkTidakAda_ditolak() {
        ditolak(JenisData.MAHASISWA, mhs("6182401999", "6182401999@student.unpar.ac.id", "AIF999999"),
                400, "kode_mk AIF999999 nggak ditemukan. impor mata kuliah dulu.");
    }

    @Test // MV5: semua salah -> valid; profil baru: password awal = NPM, id_admin = admin yang login
    void mahasiswa_valid_disimpanDenganProfil() {
        service.tambah(JenisData.MAHASISWA, mhs("6182401999", "6182401999@student.unpar.ac.id", "AIF233101"), "ADM001");
        assertArrayEquals(new Object[]{"6182401999", "Budi Santoso", "6182401999@student.unpar.ac.id", "6182401999", "ADM001"},
                db.insertKe("mahasiswa").get(0));
        assertArrayEquals(new Object[]{"6182401999", "AIF233101"}, db.insertKe("mahasiswa_mk").get(0));
    }

    // ================================================================ validasi: DOSEN (V(G) = 3)

    @Test // DV1: D1 benar -> NID berisi tanda hubung
    void dosen_nidBukanHurufAngka_ditolak() {
        ditolak(JenisData.DOSEN, baris("nid", "NID-07", "nama", "Andi", "email", "andi@unpar.ac.id"),
                400, "NID cuma boleh huruf dan angka.");
    }

    @Test // DV2a: D2 benar lewat E1 -> format email salah (ada spasi)
    void dosen_emailTidakValid_ditolak() {
        ditolak(JenisData.DOSEN, baris("nid", "NID777", "nama", "Andi", "email", "andi @unpar.ac.id"),
                400, "email andi @unpar.ac.id harus pakai domain @unpar.ac.id.");
    }

    @Test // DV2b: D2 benar lewat E2 -> format benar, domain luar kampus
    void dosen_emailDomainLuar_ditolak() {
        ditolak(JenisData.DOSEN, baris("nid", "NID777", "nama", "Andi", "email", "andi@gmail.com"),
                400, "email andi@gmail.com harus pakai domain @unpar.ac.id.");
    }

    @Test // DV2b (nilai batas): domain mahasiswa berakhiran "unpar.ac.id" tapi BUKAN "@unpar.ac.id" -> ditolak
    void dosen_emailDomainMahasiswa_ditolak() {
        ditolak(JenisData.DOSEN, baris("nid", "NID777", "nama", "Andi", "email", "andi@student.unpar.ac.id"),
                400, "email andi@student.unpar.ac.id harus pakai domain @unpar.ac.id.");
    }

    @Test // E2 tidak peka huruf besar/kecil: domain ditulis kapital tetap diterima
    void dosen_emailDomainKapital_diterima() {
        service.tambah(JenisData.DOSEN, baris("nid", "NID777", "nama", "Andi", "email", "Andi@UNPAR.AC.ID"), "ADM002");
        assertEquals(1, db.insertKe("dosen").size());
    }

    @Test // DV3: semua salah -> valid; password awal = NID
    void dosen_valid_disimpan() {
        service.tambah(JenisData.DOSEN, baris("nid", "NID777", "nama", "Andi", "email", "andi@unpar.ac.id"), "ADM002");
        assertArrayEquals(new Object[]{"NID777", "Andi", "andi@unpar.ac.id", "NID777", "ADM002"}, db.insertKe("dosen").get(0));
    }

    // ================================================================ validasi: MATA_KULIAH (V(G) = 3)

    private static Map<String, String> mk(String sks) {
        return baris("kode_mk", "AIF233777", "nama_mk", "Pengujian Perangkat Lunak", "sks", sks);
    }

    @Test // SV1: S1 benar -> sks 0, dan sks bukan angka (dibaca -1) ikut cabang ini
    void mataKuliah_sksKurangDari1_ditolak() {
        ditolak(JenisData.MATA_KULIAH, mk("0"), 400, "SKS 0 harus angka 1 sampai 9.");
        ditolak(JenisData.MATA_KULIAH, mk("tiga"), 400, "SKS tiga harus angka 1 sampai 9.");
    }

    @Test // SV2: S1 salah, S2 benar -> sks 10 (nilai batas: 9 boleh)
    void mataKuliah_sksLebihDari9_ditolak() {
        ditolak(JenisData.MATA_KULIAH, mk("10"), 400, "SKS 10 harus angka 1 sampai 9.");
    }

    @Test // SV3: semua salah -> valid pada nilai batas 1 dan 9; sks disimpan sebagai angka
    void mataKuliah_sksBatas_disimpan() {
        service.tambah(JenisData.MATA_KULIAH, mk("1"), "ADM001");
        db.ada("mata_kuliah.kode_mk", "AIF233777");
        service.tambah(JenisData.MATA_KULIAH, baris("kode_mk", "AIF233778", "nama_mk", "X", "sks", "9"), "ADM001");
        assertEquals(1, db.insertKe("mata_kuliah").get(0)[2]);
        assertEquals(9, db.insertKe("mata_kuliah").get(1)[2]);
    }

    // ================================================================ validasi: KELAS (V(G) = 4)

    private static Map<String, String> kelas(String nama, String kodeMk, String nid) {
        return baris("kode_mk", kodeMk, "nama_kelas", nama, "semester", "Genap 2026/2027", "nid", nid);
    }

    @Test // KV1: K1 benar -> huruf kecil / lebih dari satu huruf
    void kelas_namaBukanSatuHurufKapital_ditolak() {
        ditolak(JenisData.KELAS, kelas("c", "AIF233101", "NID001"), 400, "nama kelas harus satu huruf kapital, contoh A atau B.");
        ditolak(JenisData.KELAS, kelas("AB", "AIF233101", "NID001"), 400, "nama kelas harus satu huruf kapital, contoh A atau B.");
    }

    @Test // KV2: K2 benar -> mata kuliah tidak ada
    void kelas_kodeMkTidakAda_ditolak() {
        ditolak(JenisData.KELAS, kelas("C", "AIF999999", "NID001"), 400, "kode_mk AIF999999 nggak ditemukan. impor mata kuliah dulu.");
    }

    @Test // KV3: K3 benar -> dosen tidak ada
    void kelas_nidTidakAda_ditolak() {
        ditolak(JenisData.KELAS, kelas("C", "AIF233101", "NID999"), 400, "NID NID999 nggak ditemukan. impor dosen dulu.");
    }

    @Test // KV4: semua salah -> valid; id_kelas dibentuk kode_mk + "-" + nama_kelas
    void kelas_valid_idKelasDibentukOtomatis() {
        service.tambah(JenisData.KELAS, kelas("C", "AIF233101", "NID001"), "ADM001");
        assertEquals("AIF233101-C", db.insertKe("kelas").get(0)[0]);
    }

    // ================================================================ validasi: JADWAL_KULIAH (V(G) = 3)

    @Test // HV1: H1 benar -> Sabtu, dan huruf kecil "senin" (pembandingan peka huruf besar/kecil)
    void jadwalKuliah_hariTidakValid_ditolak() {
        ditolak(JenisData.JADWAL_KULIAH, kuliah("Sabtu", "07:00", "08:40", "AIF233101-A"), 400, "hari Sabtu nggak valid.");
        ditolak(JenisData.JADWAL_KULIAH, kuliah("senin", "07:00", "08:40", "AIF233101-A"), 400, "hari senin nggak valid.");
    }

    @Test // HV2: H2 benar -> kelas belum diimpor
    void jadwalKuliah_kelasTidakAda_ditolak() {
        ditolak(JenisData.JADWAL_KULIAH, kuliah("Senin", "07:00", "08:40", "AIF233101-Z"),
                400, "ID_Kelas AIF233101-Z nggak ditemukan. impor kelas dulu.");
    }

    @Test // HV3: semua salah -> valid, lanjut ke cekJam (jalur CJ4)
    void jadwalKuliah_valid_disimpan() {
        service.tambah(JenisData.JADWAL_KULIAH, kuliah("Senin", "7:00", "8:40", "AIF233101-A"), "ADM001");
        assertEquals(1, db.insertKe("jadwal_kuliah").size());
    }

    // ================================================================ cekJam (V(G) = 4), lewat JADWAL_KULIAH

    @Test // CJ1: J1 benar -> format jam mulai salah (titik, dan jam 25)
    void cekJam_mulaiTidakValid_ditolak() {
        ditolak(JenisData.JADWAL_KULIAH, kuliah("Senin", "07.00", "08:40", "AIF233101-A"), 400, "jam harus format HH:MM, contoh 07:00.");
        ditolak(JenisData.JADWAL_KULIAH, kuliah("Senin", "25:00", "08:40", "AIF233101-A"), 400, "jam harus format HH:MM, contoh 07:00.");
    }

    @Test // CJ2: J1 salah, J2 benar -> format jam selesai salah
    void cekJam_selesaiTidakValid_ditolak() {
        ditolak(JenisData.JADWAL_KULIAH, kuliah("Senin", "07:00", "jam 9", "AIF233101-A"), 400, "jam harus format HH:MM, contoh 07:00.");
    }

    @Test // CJ3: J3 benar -> selesai sama dengan mulai (nilai batas: 07:00-07:01 boleh, lihat CJ4)
    void cekJam_selesaiTidakSetelahMulai_ditolak() {
        ditolak(JenisData.JADWAL_KULIAH, kuliah("Senin", "07:00", "07:00", "AIF233101-A"),
                400, "jam selesai harus lebih besar dari jam mulai.");
    }

    @Test // CJ4: semua salah -> selisih 1 menit sudah valid
    void cekJam_selisihSatuMenit_boleh() {
        service.tambah(JenisData.JADWAL_KULIAH, kuliah("Jumat", "07:00", "07:01", "AIF233101-A"), "ADM001");
        assertEquals(1, db.insertKe("jadwal_kuliah").size());
    }

    // ================================================================ validasi: JADWAL_UJIAN (V(G) = 4)

    @Test // UV1: U1 benar -> jenis ujian bukan UTS/UAS
    void jadwalUjian_jenisTidakValid_ditolak() {
        ditolak(JenisData.JADWAL_UJIAN, ujian("Kuis", "09/12/2026", "10:30", "12:30", "AIF233101-A"), 400, "jenis ujian harus UTS atau UAS.");
    }

    @Test // UV2: U2 benar -> tanggal bukan format DD/MM/YYYY (format ISO)
    void jadwalUjian_tanggalTidakValid_ditolak() {
        ditolak(JenisData.JADWAL_UJIAN, ujian("UAS", "2026-12-09", "10:30", "12:30", "AIF233101-A"),
                400, "tanggal 2026-12-09 harus format DD/MM/YYYY.");
    }

    /*
     * TEMUAN WHITE-BOX (belum diperbaiki): tanggal yang tidak ada, mis. 31/02/2026, LOLOS validasi dan
     * tersimpan sebagai 28/02/2026. Penyebab: AdminService.TANGGAL memakai ResolverStyle SMART (bawaan
     * DateTimeFormatter.ofPattern), yang "membetulkan" tanggal 31 Februari menjadi 28 Februari.
     * Perbaikan di AdminService: DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
     * Setelah diperbaiki, hapus @Disabled supaya tes ini ikut dijalankan.
     */
    @org.junit.jupiter.api.Disabled("Temuan: 31/02/2026 diterima sebagai 28/02/2026 (ResolverStyle SMART). Lihat komentar.")
    @Test // UV2 (nilai batas tanggal): tanggal yang tidak ada di kalender harus ditolak
    void jadwalUjian_tanggalTidakAda_ditolak() {
        ditolak(JenisData.JADWAL_UJIAN, ujian("UAS", "31/02/2026", "10:30", "12:30", "AIF233101-A"),
                400, "tanggal 31/02/2026 harus format DD/MM/YYYY.");
    }

    @Test // UV3: U3 benar -> kelas tidak ada
    void jadwalUjian_kelasTidakAda_ditolak() {
        ditolak(JenisData.JADWAL_UJIAN, ujian("UTS", "09/12/2026", "10:30", "12:30", "AIF233101-Z"),
                400, "ID_Kelas AIF233101-Z nggak ditemukan. impor kelas dulu.");
    }

    @Test // UV4: semua salah -> valid; cekJam tetap dijalankan (jam terbalik ditolak), yang benar disimpan
    void jadwalUjian_valid_disimpan() {
        ditolak(JenisData.JADWAL_UJIAN, ujian("UTS", "09/12/2026", "12:30", "10:30", "AIF233101-A"),
                400, "jam selesai harus lebih besar dari jam mulai.");
        service.tambah(JenisData.JADWAL_UJIAN, ujian("UTS", "09/12/2026", "10:30", "12:30", "AIF233101-A"), "ADM001");
        assertEquals(java.sql.Date.valueOf("2026-12-09"), db.insertKe("jadwal_ujian").get(0)[2]);
    }

    // ================================================================ tambah (V(G) = 7, 6 jalur dapat dieksekusi)

    @Test // TB1: T1 benar -> error validasi = 400, tidak ada yang disimpan (lihat semua tes "ditolak" di atas)
    void tambah_errorValidasi_400() {
        ditolak(JenisData.MATA_KULIAH, mk("0"), 400, "SKS 0 harus angka 1 sampai 9.");
    }

    @Test // TB2: T2 benar -> kunci sudah ada = 409
    void tambah_sudahAda_409() {
        db.ada("dosen.nid", "NID777");
        ditolak(JenisData.DOSEN, baris("nid", "NID777", "nama", "Andi", "email", "andi@unpar.ac.id"),
                409, "NID777 sudah ada di sistem.");
    }

    @Test // TB2 untuk MAHASISWA: kunci = npm|kode_mk, jadi mata kuliah yang sama ditolak
    void tambah_mahasiswaMataKuliahSamaSudahAda_409() {
        db.ada("mahasiswa_mk", "6182401999|AIF233101");
        ditolak(JenisData.MAHASISWA, mhs("6182401999", "6182401999@student.unpar.ac.id", "AIF233101"),
                409, "Mahasiswa 6182401999 sudah mengambil mata kuliah AIF233101.");
    }

    @Test // TB3: T3 salah (bukan mahasiswa) -> satu INSERT (lihat dosen_valid_disimpan)
    void tambah_bukanMahasiswa_satuInsert() {
        service.tambah(JenisData.DOSEN, baris("nid", "NID778", "nama", "Sari", "email", "sari@unpar.ac.id"), "ADM001");
        assertEquals(1, db.sqlUpdate.size());
    }

    @Test // TB4: T3 benar, T4 salah -> profil baru: INSERT mahasiswa + INSERT mahasiswa_mk (lihat MV5)
    void tambah_mahasiswaBaru_duaInsert() {
        service.tambah(JenisData.MAHASISWA, mhs("6182401999", "6182401999@student.unpar.ac.id", "AIF233101"), "ADM001");
        assertEquals(List.of("mahasiswa", "mahasiswa_mk"),
                db.sqlUpdate.stream().map(s -> s.split(" ")[2]).toList());
    }

    @Test // TB5: T3 benar, T4 benar -> NPM sudah punya profil: hanya mata kuliah tambahan yang disimpan
    void tambah_mahasiswaProfilSudahAda_hanyaMataKuliah() {
        db.ada("mahasiswa.npm", "6182401999");
        service.tambah(JenisData.MAHASISWA, mhs("6182401999", "6182401999@student.unpar.ac.id", "AIF233101"), "ADM001");
        assertEquals(0, db.insertKe("mahasiswa").size());
        assertEquals(1, db.insertKe("mahasiswa_mk").size());
    }

    @Test // TB6: T6 benar -> pelanggaran foreign key saat INSERT = 409
    void tambah_pelanggaranForeignKey_409() {
        db.gagalJika("INSERT INTO dosen");
        ApiException e = assertThrows(ApiException.class, () ->
                service.tambah(JenisData.DOSEN, baris("nid", "NID779", "nama", "Tono", "email", "tono@unpar.ac.id"), "ADM999"));
        assertEquals(409, e.getStatus().value());
        assertEquals("data nggak bisa disimpan. cek lagi data yang dirujuk (mata kuliah, dosen, kelas, atau admin).", e.getMessage());
    }

    @Test // TB7: T7 benar -> email sudah dipakai akun lain = 409, tidak ada yang disimpan
    void tambah_emailSudahDipakai_409() {
        db.ada("dosen.email", "andi@unpar.ac.id");
        ditolak(JenisData.DOSEN, baris("nid", "NID780", "nama", "Andi", "email", "andi@unpar.ac.id"),
                409, "email andi@unpar.ac.id sudah dipakai akun lain.");
    }

    // ================================================================ hapus (V(G) = 4)

    @Test // HP1: H1 salah, H2 salah -> hapus dosen: satu DELETE
    void hapus_dosen_satuDelete() {
        service.hapus(JenisData.DOSEN, "NID001");
        assertEquals(List.of("DELETE FROM dosen WHERE nid = ?"), db.sqlUpdate);
    }

    @Test // HP2: H1 benar -> mahasiswa_mk dihapus DULU, baru mahasiswa
    void hapus_mahasiswa_mataKuliahDihapusDulu() {
        service.hapus(JenisData.MAHASISWA, "6182401101");
        assertEquals(List.of("DELETE FROM mahasiswa_mk WHERE npm = ?", "DELETE FROM mahasiswa WHERE npm = ?"), db.sqlUpdate);
    }

    @Test // HP3: H2 benar -> tidak ada baris terhapus = 404
    void hapus_tidakAda_404() {
        db.hasilDelete = 0;
        ApiException e = assertThrows(ApiException.class, () -> service.hapus(JenisData.DOSEN, "NID999"));
        assertEquals(404, e.getStatus().value());
        assertEquals("data NID999 nggak ditemukan.", e.getMessage());
    }

    @Test // HP4: H3 benar -> masih dirujuk data lain (mis. kelas punya jadwal) = 409
    void hapus_masihDipakai_409() {
        db.gagalJika("DELETE FROM kelas");
        ApiException e = assertThrows(ApiException.class, () -> service.hapus(JenisData.KELAS, "AIF233101-A"));
        assertEquals(409, e.getStatus().value());
        assertEquals("data AIF233101-A masih dipakai data lain, jadi belum bisa dihapus.", e.getMessage());
    }
}
