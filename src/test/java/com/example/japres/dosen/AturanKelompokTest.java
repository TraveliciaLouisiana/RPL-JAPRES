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
}
