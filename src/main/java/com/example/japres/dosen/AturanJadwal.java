package com.example.japres.dosen;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Aturan penetapan jadwal presentasi. Fungsi murni (TANPA database), supaya bisa diuji white-box
 * dengan JUnit biasa (lihat AturanJadwalTest). DosenService yang mengambil data dari database
 * lalu memanggil fungsi-fungsi di sini.
 *
 * Semua rentang waktu bersifat setengah terbuka [mulai, selesai): presentasi 10:00-10:30
 * TIDAK bentrok dengan kuliah 10:30-12:00.
 */
public final class AturanJadwal {

    private AturanJadwal() {}

    /** Satu rentang waktu sibuk pada tanggal tertentu, beserta alasannya (untuk pesan penolakan). */
    public record Sibuk(LocalDate tanggal, LocalTime mulai, LocalTime selesai, String alasan) {}

    public static final int RUANGAN_MAKS = 10;      // presentasi.ruangan VARCHAR(10)

    private static final String[] HARI = {"Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"};

    /**
     * Apakah [aMulai, aSelesai) dan [bMulai, bSelesai) tumpang tindih?
     * Ditulis dengan dua keputusan terpisah agar mudah dihitung pada basis path testing.
     */
    public static boolean tumpangTindih(LocalTime aMulai, LocalTime aSelesai, LocalTime bMulai, LocalTime bSelesai) {
        if (!aMulai.isBefore(bSelesai)) {
            return false;                     // a mulai saat / setelah b selesai
        }
        if (!bMulai.isBefore(aSelesai)) {
            return false;                     // b mulai saat / setelah a selesai
        }
        return true;
    }

    /**
     * Memeriksa slot presentasi yang dipilih Dosen. Mengembalikan daftar alasan penolakan;
     * daftar KOSONG berarti slot boleh dipakai.
     *
     * Aturan:
     *  1. Ruangan wajib diisi, maksimal 10 karakter (batas kolom presentasi.ruangan).
     *  2. Jam selesai harus setelah jam mulai (CHECK pada tabel presentasi).
     *  3. Hanya Senin-Jumat (asumsi: kalender penjadwalan hanya menampilkan hari kerja).
     *  4. Tidak boleh bentrok dengan rentang sibuk mana pun pada tanggal yang sama
     *     (kuliah & ujian anggota, jadwal mengawas & mengajar Dosen, presentasi lain).
     */
    public static List<String> cekSlot(LocalDate tanggal, LocalTime mulai, LocalTime selesai,
                                       String ruangan, List<Sibuk> sibuk) {
        List<String> alasan = new ArrayList<>();

        if (ruangan == null || ruangan.isBlank()) {
            alasan.add("Ruangan wajib diisi.");
        } else if (ruangan.trim().length() > RUANGAN_MAKS) {
            alasan.add("Kode ruangan maksimal " + RUANGAN_MAKS + " karakter.");
        }

        if (!selesai.isAfter(mulai)) {
            alasan.add("Jam selesai harus setelah jam mulai.");
            return alasan;                    // rentang tidak valid: pemeriksaan bentrok tidak ada artinya
        }

        DayOfWeek hari = tanggal.getDayOfWeek();
        if (hari == DayOfWeek.SATURDAY || hari == DayOfWeek.SUNDAY) {
            alasan.add("Presentasi hanya dapat dijadwalkan pada hari Senin-Jumat.");
        }

        for (Sibuk s : sibuk) {
            if (!s.tanggal().equals(tanggal)) {
                continue;
            }
            if (tumpangTindih(mulai, selesai, s.mulai(), s.selesai())) {
                alasan.add("Bentrok dengan " + s.alasan() + " (" + jam(s.mulai()) + "-" + jam(s.selesai()) + ").");
            }
        }
        return alasan;
    }

    public static final int DURASI_MIN = 1;         // menit; tugas_besar.durasi_presentasi CHECK (> 0)
    public static final int DURASI_MAKS = 240;      // menit (4 jam); asumsi batas wajar, bukan aturan SRS

    /**
     * Boleh mengubah durasi presentasi tugas besar? Mengembalikan null bila boleh, atau pesan penolakan.
     * Durasi berlaku sama untuk semua kelompok (SRS), jadi durasi hanya boleh diubah selama BELUM ada
     * satu pun jadwal presentasi di tugas besar itu; kalau sudah ada, jadwalnya harus dihapus dulu.
     */
    public static String cekDurasi(int durasi, int jumlahPresentasi) {
        if (durasi < DURASI_MIN) {
            return "Durasi presentasi minimal " + DURASI_MIN + " menit.";
        }
        if (durasi > DURASI_MAKS) {
            return "Durasi presentasi maksimal " + DURASI_MAKS + " menit.";
        }
        if (jumlahPresentasi > 0) {
            return "Durasi tidak dapat diubah karena sudah ada " + jumlahPresentasi
                    + " jadwal presentasi. Hapus jadwal tersebut terlebih dahulu.";
        }
        return null;
    }

    /** "Senin" -> MONDAY, dst. Dipakai untuk memetakan jadwal_kuliah (per hari) ke tanggal dalam satu minggu. */
    public static DayOfWeek hariKe(String hari) {
        for (int i = 0; i < HARI.length; i++) {
            if (HARI[i].equalsIgnoreCase(hari == null ? "" : hari.trim())) {
                return DayOfWeek.of(i + 1);
            }
        }
        throw new IllegalArgumentException("Nama hari tidak dikenali: " + hari);
    }

    /** Tanggal hari tertentu pada minggu yang dimulai hari Senin {@code senin}. */
    public static LocalDate tanggalDiMinggu(LocalDate senin, String hari) {
        return senin.plusDays(hariKe(hari).getValue() - 1L);
    }

    /** Hari Senin dari minggu yang memuat {@code tanggal} (minggu dimulai hari Senin). */
    public static LocalDate seninDari(LocalDate tanggal) {
        return tanggal.minusDays(tanggal.getDayOfWeek().getValue() - 1L);
    }

    public static String namaHari(LocalDate tanggal) {
        return HARI[tanggal.getDayOfWeek().getValue() - 1];
    }

    private static String jam(LocalTime t) {
        return String.format("%02d:%02d", t.getHour(), t.getMinute());
    }
}
