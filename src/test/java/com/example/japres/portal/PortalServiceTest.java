package com.example.japres.portal;

import com.example.japres.common.ApiException;
import com.example.japres.portal.PortalModels.MataKuliah;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pengujian WHITE-BOX untuk PortalService (fitur mahasiswa): angkatan, singkatan, simpan, keluar,
 * simpanFrs, dan sudahIsiFrs. Tanpa Spring / PostgreSQL: database diganti FakePortalJdbc.
 *   ./gradlew test --tests "com.example.japres.portal.*"
 *
 * Setiap kondisi dari keputusan majemuk dihitung sendiri. Keputusan per metode:
 *
 * angkatan(npm): A1 npm null?  A2 panjang < 5?  A3 digit ke-4..5 bukan angka?
 *   V(G) = 3 + 1 = 4 (AN1..AN4)
 *
 * singkatan(nama): G1 for: masih ada kata?  G2 kata kosong?
 *   V(G) = 2 + 1 = 3 (SK1..SK3)
 *
 * simpan(npm, idKelompok): S1 kelompok tidak ada?  S2 mata kuliah tidak di FRS (stream tanpa hasil)?
 *   S3 dikunci?  S4 sudah anggota (sudahDi != null && > 0)?  S5 penuh (jumlah != null && >= kuota)?
 *   V(G) = 5 + 1 = 6 (SP1..SP6). Cabang "!= null" tidak bisa dilalui: COUNT(*) selalu menghasilkan angka.
 *
 * keluar(npm, idKelompok): K1 kelompok tidak ada?  K2 dikunci?  K3 tidak ada baris terhapus?
 *   V(G) = 3 + 1 = 4 (KL1..KL4)
 *
 * simpanFrs(npm, idKelas): F1 idKelas null?  F2 idKelas kosong?  F3 FRS sudah ada?
 *   F4 for (validasi): masih ada kelas?  F5 kelas tidak ada?  F6 mata kuliah bukan milik mahasiswa?
 *   F7 mata kuliah dipilih dua kali?  F8 for (insert): masih ada kelas?
 *   V(G) = 8 + 1 = 9 (FR1..FR8). Jalur "F8 tanpa iterasi setelah F4 beriterasi" tidak mungkin dilalui
 *   (kedua loop memakai daftar yang sama), sehingga basis yang bisa dieksekusi berisi 8 jalur.
 *
 * sudahIsiFrs(npm): Q1 jumlah > 0?  V(G) = 2 (QF1..QF2)
 *
 * Batasan: profil, mataKuliah, jadwalKuliah, kelompok, dan pilihanFrs hanya berisi query + pemetaan baris
 * (RowMapper / RowCallbackHandler), bukan logika percabangan, sehingga diuji lewat black-box / integrasi.
 * @Transactional (rollback) dan SELECT ... FOR UPDATE (kuota saat dua mahasiswa menyimpan bersamaan)
 * tidak aktif di unit test tanpa Spring / PostgreSQL.
 */
class PortalServiceTest {

    private static final String NPM = "6182301001";
    private static final String TB = "TB01";
    private static final String KLP = "KLP-RPL-01";

    private FakePortalJdbc db;
    private PortalService service;

    @BeforeEach
    void siapkan() {
        db = new FakePortalJdbc()
                .mataKuliah(mk("AIF233101", TB, 4))
                .kelompok(KLP, TB)
                .kelas("AIF233101-A", "AIF233101")
                .kelas("AIF233101-B", "AIF233101")
                .kelas("AIF233102-A", "AIF233102")
                .mkMahasiswa(NPM, "AIF233101")
                .mkMahasiswa(NPM, "AIF233102");
        service = new PortalService(db);
    }

    private static MataKuliah mk(String kode, String idTugasBesar, int kuota) {
        return new MataKuliah(kode, "RPL", "Rekayasa Perangkat Lunak", 3, "A", kode + "-A",
                "Ganjil 2026/2027", idTugasBesar, kuota, 30, false);
    }

    private void ditolak(Executable aksi, int status, String pesan) {
        ApiException e = assertThrows(ApiException.class, aksi);
        assertEquals(status, e.getStatus().value());
        assertEquals(pesan, e.getMessage());
        assertTrue(db.sqlUpdate.isEmpty(), "tidak boleh ada data yang diubah");
    }

    // ================================================================ angkatan (V(G) = 4)

    @Test // AN1: A1 benar -> npm null
    void angkatan_npmNull_strip() {
        assertEquals("-", PortalService.angkatan(null));
    }

    @Test // AN2: A1 salah, A2 benar -> kurang dari 5 karakter
    void angkatan_npmTerlaluPendek_strip() {
        assertEquals("-", PortalService.angkatan("6182"));
    }

    @Test // AN3: A2 salah, A3 benar -> digit ke-4..5 bukan angka
    void angkatan_digitAngkatanBukanAngka_strip() {
        assertEquals("-", PortalService.angkatan("618AB01002"));
    }

    @Test // AN4: semua salah -> "20" + digit ke-4..5; nilai batas panjang tepat 5
    void angkatan_npmValid_tahunAngkatan() {
        assertEquals("2026", PortalService.angkatan("6182601002"));
        assertEquals("2023", PortalService.angkatan("61823"));
    }

    // ================================================================ singkatan (V(G) = 3)

    @Test // SK1: G1 satu iterasi, G2 salah -> satu kata
    void singkatan_satuKata() {
        assertEquals("K", PortalService.singkatan("Kalkulus"));
    }

    @Test // SK2: G1 beberapa iterasi -> huruf pertama tiap kata, dijadikan kapital, spasi berlebih diabaikan
    void singkatan_beberapaKata_hurufKapital() {
        assertEquals("RPL", PortalService.singkatan("  rekayasa   Perangkat lunak "));
    }

    @Test // SK3: G2 benar -> nama kosong menghasilkan satu "kata" kosong yang dilewati
    void singkatan_namaKosong_stringKosong() {
        assertEquals("", PortalService.singkatan("   "));
    }

    // ================================================================ simpan (V(G) = 6)

    @Test // SP1: S1 benar -> kelompok tidak ada
    void simpan_kelompokTidakAda_404() {
        ditolak(() -> service.simpan(NPM, "KLP-XXX-99"), 404, "Kelompok tidak ditemukan.");
    }

    @Test // SP2: S2 benar -> kelompok milik tugas besar yang tidak diambil mahasiswa
    void simpan_tidakTerdaftarDiMataKuliah_403() {
        db.kelompok("KLP-PBW-01", "TB99");
        ditolak(() -> service.simpan(NPM, "KLP-PBW-01"), 403, "Anda tidak terdaftar pada mata kuliah ini.");
    }

    @Test // SP3: S3 benar -> dosen sudah mengunci kelompok
    void simpan_dikunci_409() {
        db.dikunci = true;
        ditolak(() -> service.simpan(NPM, KLP), 409,
                "Dosen sudah mengunci kelompok, sehingga Anda tidak dapat masuk atau pindah kelompok.");
    }

    @Test // SP4: S4 benar -> sudah di kelompok yang dipilih: tidak ada perubahan
    void simpan_sudahAnggota_tidakBerubah() {
        db.sudahAnggota = 1;
        service.simpan(NPM, KLP);
        assertTrue(db.sqlUpdate.isEmpty());
    }

    @Test // SP5: S5 benar -> nilai batas jumlah == kuota: penuh
    void simpan_kelompokPenuh_409() {
        db.jumlahAnggota = 4;
        ditolak(() -> service.simpan(NPM, KLP), 409,
                "Kelompok ini sudah penuh (kuota 4 anggota). Silakan pilih kelompok lain.");
    }

    @Test // SP6: semua salah -> nilai batas jumlah == kuota - 1: hapus keanggotaan lama lalu masuk
    void simpan_masihAdaTempat_hapusLamaLaluMasuk() {
        db.jumlahAnggota = 3;
        service.simpan(NPM, KLP);
        assertEquals(2, db.sqlUpdate.size());
        assertTrue(db.sqlUpdate.get(0).startsWith("DELETE FROM anggota_kelompok"));
        assertArrayEquals(new Object[]{NPM, TB}, db.argUpdate.get(0));
        assertEquals(1, db.insertKe("anggota_kelompok").size());
        assertArrayEquals(new Object[]{KLP, NPM}, db.insertKe("anggota_kelompok").get(0));
    }

    // ================================================================ keluar (V(G) = 4)

    @Test // KL1: K1 benar -> kelompok tidak ada
    void keluar_kelompokTidakAda_404() {
        ditolak(() -> service.keluar(NPM, "KLP-XXX-99"), 404, "Kelompok tidak ditemukan.");
    }

    @Test // KL2: K2 benar -> dosen sudah mengunci kelompok
    void keluar_dikunci_409() {
        db.dikunci = true;
        ditolak(() -> service.keluar(NPM, KLP), 409,
                "Kelompok sudah dikunci oleh Dosen, sehingga Anda tidak dapat keluar dari kelompok.");
    }

    @Test // KL3: K3 benar -> mahasiswa bukan anggota (tidak ada baris terhapus)
    void keluar_bukanAnggota_404() {
        db.hasilDelete = 0;
        ApiException e = assertThrows(ApiException.class, () -> service.keluar(NPM, KLP));
        assertEquals(404, e.getStatus().value());
        assertEquals("Anda bukan anggota kelompok ini.", e.getMessage());
    }

    @Test // KL4: semua salah -> keanggotaan dihapus
    void keluar_anggota_berhasil() {
        service.keluar(NPM, KLP);
        assertEquals(1, db.sqlUpdate.size());
        assertTrue(db.sqlUpdate.get(0).startsWith("DELETE FROM anggota_kelompok"));
        assertArrayEquals(new Object[]{KLP, NPM}, db.argUpdate.get(0));
    }

    // ================================================================ simpanFrs (V(G) = 9, 8 jalur bisa dieksekusi)

    @Test // FR1: F1 benar -> idKelas null
    void simpanFrs_null_400() {
        ditolak(() -> service.simpanFrs(NPM, null), 400, "Pilih minimal satu kelas.");
    }

    @Test // FR2: F1 salah, F2 benar -> daftar kosong
    void simpanFrs_kosong_400() {
        ditolak(() -> service.simpanFrs(NPM, List.of()), 400, "Pilih minimal satu kelas.");
    }

    @Test // FR3: F3 benar -> FRS sudah pernah disimpan
    void simpanFrs_sudahIsi_409() {
        db.jumlahFrs = 3;
        ditolak(() -> service.simpanFrs(NPM, List.of("AIF233101-A")), 409, "FRS Anda sudah tersimpan sebelumnya.");
    }

    @Test // FR4: F5 benar -> kelas tidak ada di database
    void simpanFrs_kelasTidakAda_404() {
        ditolak(() -> service.simpanFrs(NPM, List.of("XXX-Z")), 404, "Kelas tidak ditemukan: XXX-Z");
    }

    @Test // FR5: F6 benar -> mata kuliah tidak diberikan admin untuk mahasiswa ini
    void simpanFrs_mataKuliahBukanMilikMahasiswa_400() {
        db.kelas("AIF299999-A", "AIF299999");
        ditolak(() -> service.simpanFrs(NPM, List.of("AIF299999-A")), 400,
                "Mata kuliah AIF299999 tidak ada di daftar mata kuliah Anda.");
    }

    @Test // FR6: F7 benar -> dua kelas dari mata kuliah yang sama
    void simpanFrs_duaKelasSatuMataKuliah_400() {
        ditolak(() -> service.simpanFrs(NPM, List.of("AIF233101-A", "AIF233101-B")), 400,
                "Satu mata kuliah hanya boleh dipilih satu kelas.");
    }

    @Test // FR7: F4 iterasi ke-2 gagal -> kelas pertama yang valid TIDAK ikut tersimpan
    void simpanFrs_kelasKeduaGagal_tidakAdaYangDisimpan() {
        ditolak(() -> service.simpanFrs(NPM, List.of("AIF233101-A", "XXX-Z")), 404, "Kelas tidak ditemukan: XXX-Z");
    }

    @Test // FR8: semua salah -> setiap kelas disimpan, berurutan
    void simpanFrs_valid_semuaKelasDisimpan() {
        service.simpanFrs(NPM, List.of("AIF233101-A", "AIF233102-A"));
        List<Object[]> insert = db.insertKe("frs_mengambil");
        assertEquals(2, insert.size());
        assertArrayEquals(new Object[]{NPM, "AIF233101-A"}, insert.get(0));
        assertArrayEquals(new Object[]{NPM, "AIF233102-A"}, insert.get(1));
    }

    // ================================================================ sudahIsiFrs (V(G) = 2)

    @Test // QF1: Q1 salah -> belum ada FRS
    void sudahIsiFrs_belumAda_false() {
        assertFalse(service.sudahIsiFrs(NPM));
    }

    @Test // QF2: Q1 benar -> sudah ada FRS
    void sudahIsiFrs_sudahAda_true() {
        db.jumlahFrs = 1;
        assertTrue(service.sudahIsiFrs(NPM));
    }
}
