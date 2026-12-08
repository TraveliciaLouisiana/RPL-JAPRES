package com.example.japres.dosen;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pengujian WHITE-BOX untuk AturanKelompok (basis path testing).
 * Tidak memakai Spring / database, jadi bisa dijalankan tanpa PostgreSQL:
 *   ./gradlew test --tests "com.example.japres.dosen.AturanKelompokTest"
 *
 * idBaru(idDiTugasBesar, namaMk, nomor, idTerpakai) punya 4 keputusan:
 *   D1 for: masih ada id di tugas besar ini?    D2 id cocok pola KLP-XXX-nn? (lalu break)
 *   D3 setelah loop: awalan masih null?          D4 while: id calon sudah dipakai?
 *   V(G) = 4 + 1 = 5 jalur independen -> P1..P5.
 *
 * nomorBaru(namaKelompok) punya 3 keputusan:
 *   N1 for: masih ada nama?   N2 nama tidak cocok "Kelompok N"?   N3 n > terbesar?
 *   V(G) = 3 + 1 = 4 jalur independen -> Q1..Q4.
 *
 * cekKuota(kuotaBaru, anggotaTerbanyak): 3 keputusan (K1 < 1?, K2 > 20?, K3 < anggota terbanyak?) -> V(G) = 4, jalur K-1..K-4.
 * cekUbah(dikunci): 1 keputusan -> V(G) = 2.
 * cekMasukkan(...): 4 keputusan (M1 dikunci?, M2 tidak terdaftar?, M3 sudah di kelompok ini?, M4 penuh?)
 *   -> V(G) = 5, jalur M-1..M-5.
 */
class AturanKelompokTest {

    private static final String RPL = "Rekayasa Perangkat Lunak";

    // ---------------------------------------------------------------- idBaru (V(G) = 5)

    @Test // P1: D1 salah, D3 benar (awalan dari singkatan), D4 salah -> KLP-RPL-01
    void idBaru_tugasBesarBaruTanpaBentrok_mulaiDariSatu() {
        assertEquals("KLP-RPL-01", AturanKelompok.idBaru(List.of(), RPL, 1, Set.of()));
    }

    @Test // P2: D1 benar, D2 salah (id pola lain diabaikan), D3 benar
    void idBaru_hanyaIdPolaLain_awalanDariSingkatan() {
        assertEquals("KLP-PBW-01", AturanKelompok.idBaru(List.of("KELOMPOK-X"), "Pemrograman Berbasis Web", 1, Set.of()));
    }

    @Test // P3: D2 benar (break), D3 salah -> awalan ikut kelompok yang sudah ada, bukan singkatan
    void idBaru_awalanIkutKelompokYangAda() {
        assertEquals("KLP-DAG-04",
                AturanKelompok.idBaru(List.of("KLP-DAG-01"), "Desain Antarmuka Grafis", 4, Set.of("KLP-DAG-01")));
    }

    @Test // P4: D4 benar lalu salah -> tugas besar semester baru: KLP-RPL-01..04 sudah dipakai TB01, dapat 05
    void idBaru_idSemesterLainSudahDipakai_lompatKeYangKosong() {
        Set<String> terpakai = Set.of("KLP-RPL-01", "KLP-RPL-02", "KLP-RPL-03", "KLP-RPL-04");
        assertEquals("KLP-RPL-05", AturanKelompok.idBaru(List.of(), RPL, 1, terpakai));
    }

    @Test // P5: D2 salah lalu D2 benar -> id pola lain dilewati, awalan dari id cocok berikutnya
    void idBaru_idPolaLainLaluIdCocok() {
        assertEquals("KLP-RPL-02", AturanKelompok.idBaru(List.of("lama-1", "KLP-RPL-01"), RPL, 2, Set.of("KLP-RPL-01")));
    }

    @Test // nilai batas: nomor 9 -> "09", nomor 10 -> "10", nomor 100 -> "100" (minimal 2 digit)
    void idBaru_batasDigit() {
        assertEquals("KLP-VD-09", AturanKelompok.idBaru(List.of(), "Visualisasi Data", 9, Set.of()));
        assertEquals("KLP-VD-10", AturanKelompok.idBaru(List.of(), "Visualisasi Data", 9, Set.of("KLP-VD-09")));
        assertEquals("KLP-VD-100", AturanKelompok.idBaru(List.of(), "Visualisasi Data", 100, Set.of()));
    }

    // ---------------------------------------------------------------- nomorBaru (V(G) = 4)

    @Test // Q1: N1 salah -> belum ada kelompok: nomor 1
    void nomorBaru_belumAdaKelompok_satu() {
        assertEquals(1, AturanKelompok.nomorBaru(List.of()));
    }

    @Test // Q2: N2 benar -> nama dengan format lain (dan null) diabaikan
    void nomorBaru_namaFormatLain_diabaikan() {
        assertEquals(1, AturanKelompok.nomorBaru(Arrays.asList("Grup A", null)));
    }

    @Test // Q3: N2 salah, N3 benar -> nomor terbesar + 1
    void nomorBaru_satuKelompok_nomorBerikutnya() {
        assertEquals(4, AturanKelompok.nomorBaru(List.of("Kelompok 3")));
    }

    @Test // Q4: N3 salah pada nama kedua (lebih kecil) -> tetap pakai yang terbesar; huruf besar/kecil bebas
    void nomorBaru_urutanAcak_pakaiTerbesar() {
        assertEquals(5, AturanKelompok.nomorBaru(List.of("Kelompok 4", "kelompok 2")));
    }

    // ---------------------------------------------------------------- singkatan

    @Test
    void singkatan_hurufPertamaSetiapKata() {
        assertEquals("RPL", AturanKelompok.singkatan(RPL));
        assertEquals("KB", AturanKelompok.singkatan("  kecerdasan   buatan "));
    }

    @Test // kata yang diawali tanda baca dilewati
    void singkatan_lewatiTandaBaca() {
        assertEquals("PW", AturanKelompok.singkatan("Pemrograman & Web"));
    }

    @Test
    void singkatan_namaKosong_ditolak() {
        assertThrows(IllegalArgumentException.class, () -> AturanKelompok.singkatan(null));
        assertThrows(IllegalArgumentException.class, () -> AturanKelompok.singkatan("   "));
    }

    // ---------------------------------------------------------------- cekTambah (V(G) = 2)

    @Test
    void cekTambah_belumDikunci_boleh() {
        assertNull(AturanKelompok.cekTambah(false));
    }

    @Test
    void cekTambah_sudahDikunci_ditolak() {
        assertEquals("Kelompok sudah dikunci, sehingga tidak dapat menambah kelompok baru.", AturanKelompok.cekTambah(true));
    }

    // ---------------------------------------------------------------- cekKuota (V(G) = 4)

    @Test // K-1: K1 benar -> 0 ditolak (nilai batas: 1 boleh, lihat K-4)
    void cekKuota_nol_ditolak() {
        assertEquals("Kuota minimal 1 anggota per kelompok.", AturanKelompok.cekKuota(0, 0));
    }

    @Test // K-2: K1 salah, K2 benar -> 21 ditolak (nilai batas: 20 boleh)
    void cekKuota_lebihDari20_ditolak() {
        assertEquals("Kuota maksimal 20 anggota per kelompok.", AturanKelompok.cekKuota(21, 0));
    }

    @Test // K-3: K3 benar -> kuota 3 padahal ada kelompok berisi 4
    void cekKuota_kurangDariAnggotaTerbanyak_ditolak() {
        assertEquals("Ada kelompok yang sudah berisi 4 anggota, sehingga kuota tidak boleh kurang dari 4. Keluarkan anggotanya terlebih dahulu.",
                AturanKelompok.cekKuota(3, 4));
    }

    @Test // K-4: semua salah -> boleh; termasuk batas 1, 20, dan kuota sama dengan anggota terbanyak
    void cekKuota_valid_boleh() {
        assertNull(AturanKelompok.cekKuota(1, 0));
        assertNull(AturanKelompok.cekKuota(4, 4));
        assertNull(AturanKelompok.cekKuota(20, 5));
    }

    // ---------------------------------------------------------------- cekUbah (V(G) = 2)

    @Test
    void cekUbah_dikunciDitolak_belumDikunciBoleh() {
        assertEquals("Kelompok sudah dikunci. Buka kunci kelompok terlebih dahulu untuk mengubahnya.", AturanKelompok.cekUbah(true));
        assertNull(AturanKelompok.cekUbah(false));
    }

    // ---------------------------------------------------------------- cekMasukkan (V(G) = 5)

    @Test // M-1: M1 benar -> kelompok dikunci
    void cekMasukkan_dikunci_ditolak() {
        assertEquals("Kelompok sudah dikunci. Buka kunci kelompok terlebih dahulu untuk mengubahnya.",
                AturanKelompok.cekMasukkan(true, true, false, 0, 5));
    }

    @Test // M-2: M2 benar -> mahasiswa tidak mengambil mata kuliah ini
    void cekMasukkan_tidakTerdaftar_ditolak() {
        assertEquals("Mahasiswa ini tidak mengambil mata kuliah ini pada semester tersebut.",
                AturanKelompok.cekMasukkan(false, false, false, 0, 5));
    }

    @Test // M-3: M3 benar -> sudah anggota kelompok tujuan
    void cekMasukkan_sudahDiKelompokIni_ditolak() {
        assertEquals("Mahasiswa ini sudah menjadi anggota kelompok tersebut.",
                AturanKelompok.cekMasukkan(false, true, true, 2, 5));
    }

    @Test // M-4: M4 benar -> kelompok penuh (nilai batas: 5 anggota, kuota 5)
    void cekMasukkan_penuh_ditolak() {
        assertEquals("Kelompok sudah penuh (kuota 5 anggota).", AturanKelompok.cekMasukkan(false, true, false, 5, 5));
    }

    @Test // M-5: semua salah -> boleh (nilai batas: 4 anggota, kuota 5 -> masih ada 1 tempat)
    void cekMasukkan_masihAdaTempat_boleh() {
        assertNull(AturanKelompok.cekMasukkan(false, true, false, 4, 5));
    }
}
