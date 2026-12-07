package com.example.japres.dosen;

import com.example.japres.dosen.AturanJadwal.Sibuk;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pengujian WHITE-BOX untuk AturanJadwal (basis path testing). Tanpa Spring / database:
 *   ./gradlew test --tests "com.example.japres.dosen.AturanJadwalTest"
 *
 * tumpangTindih: 2 keputusan (T1 aMulai >= bSelesai?, T2 bMulai >= aSelesai?) -> V(G) = 3, jalur J1..J3.
 *
 * cekSlot: setiap kondisi dari keputusan majemuk dihitung sendiri:
 *   C1a ruangan null?   C1b ruangan kosong?   C2 ruangan > 10 karakter?
 *   C3 selesai tidak setelah mulai?           C4a Sabtu?   C4b Minggu?
 *   C5 for: masih ada sibuk?   C6 tanggal sibuk berbeda?   C7 tumpang tindih?
 *   V(G) = 9 + 1 = 10 jalur independen -> P1..P10.
 *
 * cekDurasi: 3 keputusan (E1 durasi < 1?, E2 durasi > 240?, E3 sudah ada presentasi?) -> V(G) = 4, jalur D1..D4.
 */
class AturanJadwalTest {

    private static final LocalDate RABU = LocalDate.of(2026, 12, 9);     // Rabu
    private static final LocalDate KAMIS = LocalDate.of(2026, 12, 10);
    private static final LocalDate SABTU = LocalDate.of(2026, 12, 12);
    private static final LocalDate MINGGU = LocalDate.of(2026, 12, 13);

    private static LocalTime t(String s) { return LocalTime.parse(s); }

    private static Sibuk sibuk(LocalDate tgl, String mulai, String selesai, String alasan) {
        return new Sibuk(tgl, t(mulai), t(selesai), alasan);
    }

    // ================================================================ tumpangTindih (V(G) = 3)

    @Test // J1: T1 benar -> a mulai tepat saat b selesai (batas): tidak bentrok
    void tumpangTindih_aMulaiSaatBSelesai_tidakBentrok() {
        assertFalse(AturanJadwal.tumpangTindih(t("10:30"), t("11:00"), t("10:00"), t("10:30")));
    }

    @Test // J2: T1 salah, T2 benar -> a selesai tepat saat b mulai (batas): tidak bentrok
    void tumpangTindih_aSelesaiSaatBMulai_tidakBentrok() {
        assertFalse(AturanJadwal.tumpangTindih(t("10:00"), t("10:30"), t("10:30"), t("12:00")));
    }

    @Test // J3: T1 salah, T2 salah -> irisan 1 menit: bentrok
    void tumpangTindih_irisanSatuMenit_bentrok() {
        assertTrue(AturanJadwal.tumpangTindih(t("10:00"), t("10:31"), t("10:30"), t("12:00")));
    }

    @Test // tambahan: a sepenuhnya di dalam b
    void tumpangTindih_diDalam_bentrok() {
        assertTrue(AturanJadwal.tumpangTindih(t("10:15"), t("10:45"), t("10:00"), t("12:00")));
    }

    // ================================================================ cekSlot (V(G) = 10)

    @Test // P1: C1a benar -> ruangan null ditolak (pemeriksaan lain tetap berjalan; di sini tidak ada yang lain)
    void cekSlot_ruanganNull_ditolak() {
        List<String> r = AturanJadwal.cekSlot(RABU, t("10:00"), t("10:30"), null, List.of());
        assertEquals(List.of("Ruangan wajib diisi."), r);
    }

    @Test // P2: C1a salah, C1b benar -> ruangan hanya spasi ditolak
    void cekSlot_ruanganKosong_ditolak() {
        assertEquals(List.of("Ruangan wajib diisi."),
                AturanJadwal.cekSlot(RABU, t("10:00"), t("10:30"), "   ", List.of()));
    }

    @Test // P3: C2 benar -> 11 karakter ditolak (nilai batas: 10 karakter boleh, lihat P4)
    void cekSlot_ruangan11Karakter_ditolak() {
        assertEquals(List.of("Kode ruangan maksimal 10 karakter."),
                AturanJadwal.cekSlot(RABU, t("10:00"), t("10:30"), "Lab.0900017", List.of()));
    }

    @Test // P4: semua salah, list sibuk kosong (C5 salah) -> lolos. Ruangan tepat 10 karakter (batas).
    void cekSlot_slotBebas_lolos() {
        assertTrue(AturanJadwal.cekSlot(RABU, t("10:00"), t("10:30"), "Lab.090001", List.of()).isEmpty());
    }

    @Test // P5: C3 benar -> selesai sama dengan mulai ditolak dan langsung berhenti
    void cekSlot_selesaiTidakSetelahMulai_ditolak() {
        List<Sibuk> s = List.of(sibuk(RABU, "09:00", "12:00", "Kuliah Arya"));
        assertEquals(List.of("Jam selesai harus setelah jam mulai."),
                AturanJadwal.cekSlot(RABU, t("10:00"), t("10:00"), "9018", s));
    }

    @Test // P6: C4a benar -> Sabtu ditolak
    void cekSlot_sabtu_ditolak() {
        assertEquals(List.of("Presentasi hanya dapat dijadwalkan pada hari Senin-Jumat."),
                AturanJadwal.cekSlot(SABTU, t("10:00"), t("10:30"), "9018", List.of()));
    }

    @Test // P7: C4a salah, C4b benar -> Minggu ditolak
    void cekSlot_minggu_ditolak() {
        assertEquals(List.of("Presentasi hanya dapat dijadwalkan pada hari Senin-Jumat."),
                AturanJadwal.cekSlot(MINGGU, t("10:00"), t("10:30"), "9018", List.of()));
    }

    @Test // P8: C5 benar, C6 benar -> sibuk pada tanggal lain diabaikan
    void cekSlot_sibukTanggalLain_lolos() {
        List<Sibuk> s = List.of(sibuk(KAMIS, "10:00", "10:30", "Mengawas UAS"));
        assertTrue(AturanJadwal.cekSlot(RABU, t("10:00"), t("10:30"), "9018", s).isEmpty());
    }

    @Test // P9: C5 benar, C6 salah, C7 benar -> bentrok, alasan disebutkan
    void cekSlot_bentrokKuliah_ditolak() {
        List<Sibuk> s = List.of(sibuk(RABU, "10:15", "12:00", "Kuliah Arya Dimas Prakoso (Kecerdasan Buatan)"));
        assertEquals(List.of("Bentrok dengan Kuliah Arya Dimas Prakoso (Kecerdasan Buatan) (10:15-12:00)."),
                AturanJadwal.cekSlot(RABU, t("10:00"), t("10:30"), "9018", s));
    }

    @Test // P10: C5 benar, C6 salah, C7 salah -> berdampingan tepat (batas setengah terbuka): lolos
    void cekSlot_berdampinganTepat_lolos() {
        List<Sibuk> s = List.of(
                sibuk(RABU, "09:00", "10:00", "Mengawas UAS"),
                sibuk(RABU, "10:30", "12:00", "Presentasi Kelompok 3"));
        assertTrue(AturanJadwal.cekSlot(RABU, t("10:00"), t("10:30"), "9018", s).isEmpty());
    }

    @Test // tambahan: beberapa alasan sekaligus dilaporkan semuanya
    void cekSlot_banyakAlasan_semuaDilaporkan() {
        List<Sibuk> s = List.of(
                sibuk(RABU, "10:00", "11:00", "Kuliah A"),
                sibuk(RABU, "10:20", "10:40", "Presentasi Kelompok 4"));
        assertEquals(3, AturanJadwal.cekSlot(RABU, t("10:00"), t("10:30"), "", s).size());
    }

    // ================================================================ cekDurasi (V(G) = 4)

    @Test // D1: E1 benar -> 0 menit ditolak (nilai batas: 1 menit boleh, lihat D4)
    void cekDurasi_nol_ditolak() {
        assertEquals("Durasi presentasi minimal 1 menit.", AturanJadwal.cekDurasi(0, 0));
    }

    @Test // D2: E1 salah, E2 benar -> 241 menit ditolak (nilai batas: 240 boleh)
    void cekDurasi_lebihDari240_ditolak() {
        assertEquals("Durasi presentasi maksimal 240 menit.", AturanJadwal.cekDurasi(241, 0));
    }

    @Test // D3: E1 salah, E2 salah, E3 benar -> sudah ada jadwal presentasi: ditolak
    void cekDurasi_sudahAdaPresentasi_ditolak() {
        assertEquals("Durasi tidak dapat diubah karena sudah ada 2 jadwal presentasi. Hapus jadwal tersebut terlebih dahulu.",
                AturanJadwal.cekDurasi(40, 2));
    }

    @Test // D4: semua salah -> boleh; termasuk nilai batas 1 dan 240 menit, dan durasi bebas seperti 37 menit
    void cekDurasi_belumAdaPresentasi_boleh() {
        assertEquals(null, AturanJadwal.cekDurasi(1, 0));
        assertEquals(null, AturanJadwal.cekDurasi(37, 0));
        assertEquals(null, AturanJadwal.cekDurasi(240, 0));
    }

    // ================================================================ pemetaan hari -> tanggal

    @Test
    void hariKe_namaHariIndonesia() {
        assertEquals(DayOfWeek.MONDAY, AturanJadwal.hariKe("Senin"));
        assertEquals(DayOfWeek.FRIDAY, AturanJadwal.hariKe(" jumat "));
        assertThrows(IllegalArgumentException.class, () -> AturanJadwal.hariKe("Monday"));
        assertThrows(IllegalArgumentException.class, () -> AturanJadwal.hariKe(null));
    }

    @Test
    void tanggalDiMinggu_danSeninDari() {
        LocalDate senin = LocalDate.of(2026, 12, 7);
        assertEquals(RABU, AturanJadwal.tanggalDiMinggu(senin, "Rabu"));
        assertEquals(senin, AturanJadwal.seninDari(RABU));
        assertEquals(senin, AturanJadwal.seninDari(senin));
        assertEquals(senin, AturanJadwal.seninDari(MINGGU));       // Minggu ikut minggu yang dimulai Senin sebelumnya
        assertEquals("Rabu", AturanJadwal.namaHari(RABU));
    }
}
